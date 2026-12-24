package com.alfred.wearbridge.core.compat.adaptation

import com.alfred.wearbridge.core.compat.ScanFallbackReason
import com.alfred.wearbridge.core.compat.ScanMode
import com.alfred.wearbridge.core.compat.StaticUnitStatus
import com.alfred.wearbridge.core.platform.DeviceProfile
import com.alfred.wearbridge.core.version.FlexibleVersionComparator

/** Layer-1 installed Android package metadata gathered from `PackageManager` or test fakes. */
data class InstalledAppFact(
    val installed: Boolean,
    val versionName: String? = null,
    val longVersionCode: Long? = null,
    val providerClasses: Set<String> = emptySet(),
    val providerAuthorities: Set<String> = emptySet(),
    val metaData: Map<String, String> = emptyMap(),
    val signingCertSha256s: Set<String> = emptySet(),
    val dexObservedClasses: Set<String> = emptySet(),
    val dexObservedStrings: Set<String> = emptySet(),
)

/** Layer-1/3 telemetry snapshot for a Wear OS companion app (e.g. WatchLink / WearDirtyFrag). */
data class WatchCompanionFact(
    val connected: Boolean = false,
    val appVersion: String? = null,
    val appVersionCode: Long? = null,
    val protocolVersion: Int = 0,
    val certVerified: Boolean = true,
    val securityError: String? = null,
    val lastKnownVersion: String? = null,
    val watchSdk: Int = 0,
)

/** Layer-2 DexKit static bytecode scan summary for one target package. */
data class StaticScanFact(
    val scanned: Boolean = false,
    val isScanning: Boolean = false,
    val scanMode: ScanMode? = null,
    val scanFallbackReason: ScanFallbackReason? = null,
    val unitStatuses: Map<String, StaticUnitStatus> = emptyMap(),
    val summaryReason: String? = null,
)

/** Layer-3 LSPosed scope & live runtime telemetry snapshot for one target package. */
data class RuntimeTelemetryFact(
    val moduleActive: Boolean = false,
    val inLspScope: Boolean? = null,
    val trippedUnitIds: Set<String> = emptySet(),
    val runtimeObservedUnits: Int = 0,
    val runtimeInstalledHooks: Int = 0,
    val runtimeDegraded: Boolean = false,
    val trippedReason: String? = null,
)

/** Complete evaluation input for a single [SupportedAppSpec]. */
data class AppAdaptationInput(
    val deviceProfile: DeviceProfile,
    val gmsAvailable: Boolean = true,
    val installedFact: InstalledAppFact? = null,
    val watchCompanionFact: WatchCompanionFact? = null,
    val staticScanFact: StaticScanFact = StaticScanFact(),
    val runtimeFact: RuntimeTelemetryFact = RuntimeTelemetryFact(),
    val hasInstalledSiblingInFamily: Boolean = false,
)

/**
 * Pure-JVM 3-layer fusion evaluator producing deterministic [AppAdaptationEvaluation] snapshots:
 * - Layer 1: ROM applicability, install & sibling-family status, vendor/channel variant probes,
 *   Android SDK floor, and [VersionRangeSpec] matching.
 * - Layer 2: Companion DexKit static bytecode scan ([StaticScanFact]).
 * - Layer 3: LSPosed scope membership, active module check, runtime install observations, and
 *   [CircuitBreakerEngine] trip state ([RuntimeTelemetryFact]).
 */
object AppAdaptationEvaluator {

    private const val MI_HEALTH_PACKAGE = "com.mi.health"
    private const val WATCHLINK_EXPECTED_PROTOCOL_VERSION = 2

    /** Evaluates an entire [AdaptationCatalog] and resolves cross-family sibling presence automatically. */
    fun evaluateCatalog(
        catalog: AdaptationCatalog,
        deviceProfile: DeviceProfile,
        gmsAvailable: Boolean = true,
        installedByPackage: Map<String, InstalledAppFact> = emptyMap(),
        watchCompanionByAppId: Map<String, WatchCompanionFact> = emptyMap(),
        staticScanByPackage: Map<String, StaticScanFact> = emptyMap(),
        runtimeByPackage: Map<String, RuntimeTelemetryFact> = emptyMap(),
    ): List<AppAdaptationEvaluation> {
        val installedFamilyMembers = HashMap<String, MutableSet<String>>()
        for (spec in catalog.apps) {
            val fam = spec.familyId ?: continue
            if (spec.platform != HostPlatform.PHONE_ANDROID) continue
            val fact = installedByPackage[spec.packageName]
            if (fact?.installed == true) {
                val variant = detectVariant(spec, fact)
                if (variant == null || variant.supported) {
                    installedFamilyMembers.getOrPut(fam) { HashSet() }.add(spec.appId)
                }
            }
        }

        return catalog.apps.map { spec ->
            val familyInstalled = spec.familyId?.let { installedFamilyMembers[it] }.orEmpty()
            val hasSibling = familyInstalled.any { it != spec.appId }
            evaluate(
                spec = spec,
                input = AppAdaptationInput(
                    deviceProfile = deviceProfile,
                    gmsAvailable = gmsAvailable,
                    installedFact = if (spec.platform == HostPlatform.PHONE_ANDROID) {
                        installedByPackage[spec.packageName]
                    } else {
                        null
                    },
                    watchCompanionFact = if (spec.platform == HostPlatform.WEAR_OS) {
                        watchCompanionByAppId[spec.appId]
                    } else {
                        null
                    },
                    staticScanFact = staticScanByPackage[spec.packageName] ?: StaticScanFact(),
                    runtimeFact = runtimeByPackage[spec.packageName] ?: RuntimeTelemetryFact(),
                    hasInstalledSiblingInFamily = hasSibling,
                ),
            )
        }
    }

    /** Evaluates a single [SupportedAppSpec] against its 3-layer [input]. */
    fun evaluate(
        spec: SupportedAppSpec,
        input: AppAdaptationInput,
    ): AppAdaptationEvaluation {
        if (spec.platform == HostPlatform.WEAR_OS) {
            return evaluateWearCompanion(spec, input)
        }

        val fact = input.installedFact
        val isXiaomiRom = input.deviceProfile.isXiaomiRom

        // 1. ROM applicability gate: hide Xiaomi-exclusive items completely on non-Xiaomi ROMs,
        // except when an unsupported same-package variant (e.g. AOSP DeskClock) was mistakenly
        // ticked in LSPosed scope — surface REMOVE_LSP_SCOPE so the user can cleanly untick it.
        if (spec.romApplicability == RomApplicability.XIAOMI_HYPEROS_MIUI && !isXiaomiRom) {
            if (fact != null && fact.installed && spec.requiresLsposedScope && input.runtimeFact.inLspScope == true) {
                val matchedVariant = detectVariant(spec, fact)
                if (matchedVariant != null && !matchedVariant.supported) {
                    return AppAdaptationEvaluation(
                        appId = spec.appId,
                        spec = spec,
                        installed = true,
                        installedVersionName = fact.versionName,
                        installedVersionCode = fact.longVersionCode,
                        detectedVariantId = matchedVariant.variantId,
                        detectedVariantLabel = matchedVariant.displayLabel,
                        versionMatchStatus = VersionRangeMatchStatus.UNSPECIFIED,
                        state = AppAdaptationState.UNSUPPORTED_VARIANT,
                        layer1Summary = "Detected ${matchedVariant.displayLabel} (unsupported variant)",
                        layer2Summary = "Skipped DexKit scan",
                        layer3Summary = "Currently checked in LSPosed scope; unchecking is recommended",
                        reason = matchedVariant.variantHint ?: "Unsupported variant detected; skipped automatically. Uncheck it in LSPosed",
                        remediationActions = listOf(RemediationAction.REMOVE_LSP_SCOPE),
                        hiddenOnCurrentDevice = false,
                    )
                }
            }
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = false,
                state = AppAdaptationState.NOT_APPLICABLE_ROM,
                layer1Summary = "Only applies to Xiaomi MIUI / HyperOS",
                layer2Summary = "Not applicable",
                layer3Summary = "No configuration needed",
                reason = "Current system (${input.deviceProfile.displayLabel}) does not support this Xiaomi-exclusive item",
                hiddenOnCurrentDevice = true,
            )
        }

        // 2. Uninstalled phone app branches (never promoted to NOT_INSTALLED_REQUIRED by legacy switches).
        if (fact == null || !fact.installed) {
            val hideMiHealthOnNonXiaomi = !isXiaomiRom && spec.packageName == MI_HEALTH_PACKAGE
            if (spec.familyId != null && input.hasInstalledSiblingInFamily) {
                return AppAdaptationEvaluation(
                    appId = spec.appId,
                    spec = spec,
                    installed = false,
                    state = AppAdaptationState.NOT_INSTALLED_SIBLING,
                    layer1Summary = "Another installed app in the same family satisfies the requirement",
                    layer2Summary = "No scan needed",
                    layer3Summary = "No configuration needed",
                    hiddenOnCurrentDevice = false,
                )
            }
            val isRequired = spec.tier == RequirementTier.REQUIRED ||
                spec.tier == RequirementTier.REQUIRED_FAMILY_ANY
            return if (isRequired) {
                AppAdaptationEvaluation(
                    appId = spec.appId,
                    spec = spec,
                    installed = false,
                    state = AppAdaptationState.NOT_INSTALLED_REQUIRED,
                    layer1Summary = "Not installed (required app)",
                    layer2Summary = if (spec.requiresLsposedScope) "Scans automatically after install" else "No bytecode scan needed",
                    layer3Summary = if (spec.requiresLsposedScope) "Select LSPosed scope after install" else "No scope needed",
                    reason = "Required app missing: ${spec.displayName}",
                    remediationActions = listOf(RemediationAction.INSTALL_APP, RemediationAction.OPEN_STORE),
                    hiddenOnCurrentDevice = false,
                )
            } else {
                AppAdaptationEvaluation(
                    appId = spec.appId,
                    spec = spec,
                    installed = false,
                    state = AppAdaptationState.NOT_INSTALLED_OPTIONAL,
                    layer1Summary = "Not installed (optional)",
                    layer2Summary = "Not installed",
                    layer3Summary = "Not installed",
                    remediationActions = listOf(RemediationAction.OPEN_STORE),
                    hiddenOnCurrentDevice = hideMiHealthOnNonXiaomi,
                )
            }
        }

        // 3. Variant / channel detection for installed phone app.
        val variant = detectVariant(spec, fact)
        if (variant != null && !variant.supported) {
            val actions = if (spec.requiresLsposedScope && input.runtimeFact.inLspScope == true) {
                listOf(RemediationAction.REMOVE_LSP_SCOPE)
            } else {
                emptyList()
            }
            val l3 = if (spec.requiresLsposedScope && input.runtimeFact.inLspScope == true) {
                "Checked in LSPosed; unchecking is recommended"
            } else {
                "Hook skipped automatically"
            }
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant.variantId,
                detectedVariantLabel = variant.displayLabel,
                versionMatchStatus = VersionRangeMatchStatus.UNSPECIFIED,
                state = AppAdaptationState.UNSUPPORTED_VARIANT,
                layer1Summary = "Version ${formatVersion(fact)} · ${variant.displayLabel} (unsupported)",
                layer2Summary = "Static scan skipped",
                layer3Summary = l3,
                reason = variant.variantHint ?: "${variant.displayLabel} is not supported; skipped automatically",
                remediationActions = actions,
                hiddenOnCurrentDevice = false,
            )
        }

        val activeRange = variant?.versionRangeOverride ?: spec.versionRange
        val versionEval = evaluateVersionRange(
            range = activeRange,
            versionName = fact.versionName,
            versionCode = fact.longVersionCode,
            variantId = variant?.variantId,
        )
        val activeNotes = buildList {
            variant?.variantHint?.let { add(it) }
            addAll(collectActiveBehaviorNotes(activeRange, fact.versionName, fact.longVersionCode, variant?.variantId))
            versionEval.matchedRule?.let { rule ->
                if (rule.severity == RuleSeverity.DEGRADED_WARNING) add(rule.reason)
            }
        }

        val layer1Text = buildLayer1Summary(fact, variant, versionEval, input.deviceProfile.sdkInt, spec.minAndroidSdk)
        val layer2Text = buildLayer2Summary(spec, input.staticScanFact)
        val layer3Text = buildLayer3Summary(spec, input.runtimeFact)

        // 4. Highest-priority runtime safety gate: active CircuitBreaker trip.
        val relevantTrips = if (spec.linkedHookUnitIds.isNotEmpty()) {
            input.runtimeFact.trippedUnitIds.filter { it in spec.linkedHookUnitIds }
        } else {
            input.runtimeFact.trippedUnitIds.toList()
        }
        if (spec.requiresLsposedScope && relevantTrips.isNotEmpty()) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.RUNTIME_CIRCUIT_OPEN,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = input.runtimeFact.trippedReason
                    ?: "Runtime safety circuit breaker tripped: ${relevantTrips.joinToString(", ")}",
                activeNotes = activeNotes,
                remediationActions = listOf(RemediationAction.RESET_CIRCUIT_BREAKER, RemediationAction.RESCAN_APK),
                hiddenOnCurrentDevice = false,
            )
        }

        // 5. Layer-1 blocking checks: Android SDK floor, minSupported, or BLOCKING denylist.
        if (input.deviceProfile.sdkInt < spec.minAndroidSdk) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.INCOMPATIBLE_VERSION,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = "Current Android SDK ${input.deviceProfile.sdkInt} is below the minimum requirement ${spec.minAndroidSdk}",
                activeNotes = activeNotes,
                hiddenOnCurrentDevice = false,
            )
        }
        if (versionEval.status == VersionRangeMatchStatus.BELOW_MIN ||
            versionEval.status == VersionRangeMatchStatus.DENYLIST_BLOCKING
        ) {
            val actions = buildList {
                versionEval.matchedRule?.remediationAction?.let(::add)
                add(RemediationAction.OPEN_STORE)
            }.distinct()
            val reason = versionEval.matchedRule?.reason
                ?: "Current version (${formatVersion(fact)}) is below the minimum supported version ${activeRange.minSupported?.versionName.orEmpty()}"
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.INCOMPATIBLE_VERSION,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = reason,
                activeNotes = activeNotes,
                remediationActions = actions,
                hiddenOnCurrentDevice = false,
            )
        }

        // 6. Non-Hook apps conclude cleanly from Layer 1.
        if (!spec.requiresLsposedScope) {
            val nonHookState = when (versionEval.status) {
                VersionRangeMatchStatus.DENYLIST_WARNING -> AppAdaptationState.COMPATIBLE_DEGRADED
                VersionRangeMatchStatus.ABOVE_TESTED_MAX -> AppAdaptationState.COMPATIBLE_BEYOND_TESTED
                else -> AppAdaptationState.COMPATIBLE_VERIFIED
            }
            val actions = listOfNotNull(versionEval.matchedRule?.remediationAction)
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = nonHookState,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = versionEval.matchedRule?.reason,
                activeNotes = activeNotes,
                remediationActions = actions,
                hiddenOnCurrentDevice = false,
            )
        }

        // 7. Layer-2 bytecode truth takes precedence over static version range.
        val relevantUnitStatuses = filterUnitStatuses(spec, input.staticScanFact.unitStatuses)
        val hasStaticIncompatible = input.staticScanFact.scanned && relevantUnitStatuses.values.any {
            it == StaticUnitStatus.INCOMPATIBLE_STATIC || it == StaticUnitStatus.SDK_UNSUPPORTED
        }
        if (hasStaticIncompatible) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.INCOMPATIBLE_BYTECODE,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = input.staticScanFact.summaryReason ?: "DexKit static scan found key Hook symbols missing; disabled automatically",
                activeNotes = activeNotes,
                remediationActions = listOf(RemediationAction.RESCAN_APK, RemediationAction.OPEN_APP_INFO),
                hiddenOnCurrentDevice = false,
            )
        }

        // 8. Layer-3 LSPosed scope gate (before pending scan so missing scope is immediately actionable).
        if (input.runtimeFact.inLspScope == false) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.MISSING_LSPOSED_SCOPE,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = "LSPosed scope unchecked",
                activeNotes = activeNotes,
                remediationActions = listOf(RemediationAction.REQUEST_LSP_SCOPE),
                hiddenOnCurrentDevice = false,
            )
        }
        if (!input.runtimeFact.moduleActive && input.runtimeFact.inLspScope == null) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.MISSING_LSPOSED_SCOPE,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = "LSPosed module is not active yet",
                activeNotes = activeNotes,
                remediationActions = listOf(RemediationAction.REQUEST_LSP_SCOPE),
                hiddenOnCurrentDevice = false,
            )
        }

        // 9. Pending DexKit scan.
        val expectsStaticScan = spec.verificationDepth != VerificationDepth.RUNTIME_OR_VERSION_ONLY &&
            spec.linkedHookUnitIds.isNotEmpty()
        if (input.staticScanFact.isScanning || (expectsStaticScan && !input.staticScanFact.scanned)) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.PENDING_VERIFICATION,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = if (input.staticScanFact.isScanning) "Scanning APK bytecode…" else "Waiting for DexKit static scan",
                activeNotes = activeNotes,
                remediationActions = listOf(RemediationAction.RESCAN_APK),
                hiddenOnCurrentDevice = false,
            )
        }

        // 10. Available family resolution: DEGRADED vs BEYOND_TESTED vs VERIFIED.
        val hasStaticDegraded = relevantUnitStatuses.values.any { it == StaticUnitStatus.DEGRADED }
        val hasWarningRule = versionEval.status == VersionRangeMatchStatus.DENYLIST_WARNING
        val hasRuntimeDegraded = input.runtimeFact.runtimeDegraded
        val hasStaticEvidence = input.staticScanFact.scanned &&
            (relevantUnitStatuses.isNotEmpty() || input.staticScanFact.scanMode == ScanMode.REFLECT_ONLY_FALLBACK)
        val hasRuntimeEvidence = input.runtimeFact.runtimeObservedUnits > 0

        val warningActions = listOfNotNull(versionEval.matchedRule?.remediationAction)

        if (hasStaticDegraded || hasWarningRule || hasRuntimeDegraded) {
            val degradeReason = versionEval.matchedRule?.reason
                ?: input.staticScanFact.summaryReason
                ?: "Some optional Hook features are degraded"
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = AppAdaptationState.COMPATIBLE_DEGRADED,
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = degradeReason,
                activeNotes = activeNotes,
                remediationActions = warningActions,
                hiddenOnCurrentDevice = false,
            )
        }

        if (versionEval.status == VersionRangeMatchStatus.ABOVE_TESTED_MAX) {
            val verifiedBeyond = when (spec.verificationDepth) {
                VerificationDepth.FULL_DEXKIT,
                VerificationDepth.HYBRID_WITH_PROBES,
                -> hasStaticEvidence
                VerificationDepth.RUNTIME_OR_VERSION_ONLY -> hasRuntimeEvidence
            }
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = fact.versionName,
                installedVersionCode = fact.longVersionCode,
                detectedVariantId = variant?.variantId,
                detectedVariantLabel = variant?.displayLabel,
                versionMatchStatus = versionEval.status,
                state = if (verifiedBeyond) {
                    AppAdaptationState.COMPATIBLE_BEYOND_TESTED
                } else {
                    AppAdaptationState.COMPATIBLE_DEGRADED
                },
                layer1Summary = layer1Text,
                layer2Summary = layer2Text,
                layer3Summary = layer3Text,
                reason = if (verifiedBeyond) {
                    "Above the tested version limit, but bytecode/runtime verification passed"
                } else {
                    "Above the tested version limit, with no full bytecode probe coverage yet"
                },
                activeNotes = activeNotes,
                hiddenOnCurrentDevice = false,
            )
        }

        // Guard against false-positive COMPATIBLE_VERIFIED for legacy hooks with zero probes and zero runtime observations.
        val unverifiedLegacyOnly = spec.linkedHookUnitIds.isEmpty() &&
            spec.legacyHookNames.isNotEmpty() &&
            !hasRuntimeEvidence &&
            versionEval.status == VersionRangeMatchStatus.UNSPECIFIED
        val finalState = if (unverifiedLegacyOnly) {
            AppAdaptationState.COMPATIBLE_DEGRADED
        } else {
            AppAdaptationState.COMPATIBLE_VERIFIED
        }

        return AppAdaptationEvaluation(
            appId = spec.appId,
            spec = spec,
            installed = true,
            installedVersionName = fact.versionName,
            installedVersionCode = fact.longVersionCode,
            detectedVariantId = variant?.variantId,
            detectedVariantLabel = variant?.displayLabel,
            versionMatchStatus = versionEval.status,
            state = finalState,
            layer1Summary = layer1Text,
            layer2Summary = layer2Text,
            layer3Summary = layer3Text,
            reason = if (unverifiedLegacyOnly) "No declarative probes wired up and no runtime reports received" else null,
            activeNotes = activeNotes,
            hiddenOnCurrentDevice = false,
        )
    }

    private fun evaluateWearCompanion(
        spec: SupportedAppSpec,
        input: AppAdaptationInput,
    ): AppAdaptationEvaluation {
        val watch = input.watchCompanionFact
        if (watch == null || !watch.connected) {
            val lastVer = watch?.lastKnownVersion?.takeIf { it.isNotBlank() }
            val gmsHint = if (spec.romApplicability == RomApplicability.REQUIRES_GMS && !input.gmsAvailable) {
                "No Google Play Services available (required for Data Layer)"
            } else {
                null
            }
            val l1 = if (lastVer != null) "Last known version v$lastVer (watch not connected)" else "Watch-side plug-in not connected"
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = lastVer != null,
                installedVersionName = lastVer,
                versionMatchStatus = VersionRangeMatchStatus.UNSPECIFIED,
                state = AppAdaptationState.WATCH_NOT_CONNECTED,
                layer1Summary = l1,
                layer2Summary = "Watch-side app; no phone-side DexKit scan needed",
                layer3Summary = gmsHint ?: "Handshake verification runs automatically after opening the watch plug-in",
                reason = gmsHint ?: "Not connected to the watch companion plug-in; open the plug-in on the watch",
                remediationActions = listOf(RemediationAction.OPEN_WATCH_PLUGIN),
                hiddenOnCurrentDevice = false,
            )
        }

        if (!watch.certVerified || !watch.securityError.isNullOrBlank()) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = watch.appVersion,
                installedVersionCode = watch.appVersionCode,
                versionMatchStatus = VersionRangeMatchStatus.UNSPECIFIED,
                state = AppAdaptationState.INCOMPATIBLE_VERSION,
                layer1Summary = "Watch v${watch.appVersion.orEmpty()} (security authentication failed)",
                layer2Summary = "Watch-side app",
                layer3Summary = watch.securityError ?: "Signing certificate mismatch",
                reason = watch.securityError ?: "Watch and phone signing certificates do not match; use builds from the same release channel",
                remediationActions = listOf(RemediationAction.OPEN_WATCH_PLUGIN),
                hiddenOnCurrentDevice = false,
            )
        }

        if (watch.protocolVersion > 0 && watch.protocolVersion != WATCHLINK_EXPECTED_PROTOCOL_VERSION) {
            return AppAdaptationEvaluation(
                appId = spec.appId,
                spec = spec,
                installed = true,
                installedVersionName = watch.appVersion,
                installedVersionCode = watch.appVersionCode,
                versionMatchStatus = VersionRangeMatchStatus.BELOW_MIN,
                state = AppAdaptationState.INCOMPATIBLE_VERSION,
                layer1Summary = "Watch v${watch.appVersion.orEmpty()} · protocol v${watch.protocolVersion}",
                layer2Summary = "Watch-side app",
                layer3Summary = "Requires WatchLink v$WATCHLINK_EXPECTED_PROTOCOL_VERSION protocol",
                reason = "Incompatible WatchLink protocol version (watch v${watch.protocolVersion}, requires v$WATCHLINK_EXPECTED_PROTOCOL_VERSION)",
                remediationActions = listOf(RemediationAction.OPEN_WATCH_PLUGIN),
                hiddenOnCurrentDevice = false,
            )
        }

        val versionEval = evaluateVersionRange(
            range = spec.versionRange,
            versionName = watch.appVersion,
            versionCode = watch.appVersionCode,
            variantId = null,
        )
        val notes = collectActiveBehaviorNotes(spec.versionRange, watch.appVersion, watch.appVersionCode, null)
        val state = when (versionEval.status) {
            VersionRangeMatchStatus.BELOW_MIN,
            VersionRangeMatchStatus.DENYLIST_BLOCKING,
            -> AppAdaptationState.INCOMPATIBLE_VERSION
            VersionRangeMatchStatus.DENYLIST_WARNING -> AppAdaptationState.COMPATIBLE_DEGRADED
            VersionRangeMatchStatus.ABOVE_TESTED_MAX -> AppAdaptationState.COMPATIBLE_BEYOND_TESTED
            else -> AppAdaptationState.COMPATIBLE_VERIFIED
        }
        return AppAdaptationEvaluation(
            appId = spec.appId,
            spec = spec,
            installed = true,
            installedVersionName = watch.appVersion,
            installedVersionCode = watch.appVersionCode,
            versionMatchStatus = versionEval.status,
            state = state,
            layer1Summary = "Watch v${watch.appVersion ?: "?"} · protocol v$WATCHLINK_EXPECTED_PROTOCOL_VERSION",
            layer2Summary = "Same-signature HMAC-SHA256 mutual authentication passed",
            layer3Summary = "Wear OS Data Layer connected",
            reason = versionEval.matchedRule?.reason,
            activeNotes = notes,
            hiddenOnCurrentDevice = false,
        )
    }

    /** Matches an installed app against [SupportedAppSpec.variants] using declared [VariantProbeRule]s. */
    fun detectVariant(spec: SupportedAppSpec, fact: InstalledAppFact): AppVariantSpec? {
        if (spec.variants.isEmpty()) return null
        var fallback: AppVariantSpec? = null
        for (variant in spec.variants) {
            if (variant.probes.isEmpty()) {
                if (fallback == null) fallback = variant
                continue
            }
            if (variant.probes.all { matchesProbe(it, fact) }) {
                return variant
            }
        }
        return fallback
    }

    private fun matchesProbe(probe: VariantProbeRule, fact: InstalledAppFact): Boolean = when (probe) {
        is VariantProbeRule.HasProviderClass -> probe.className in fact.providerClasses
        is VariantProbeRule.HasAuthority -> probe.authority in fact.providerAuthorities
        is VariantProbeRule.HasMetaData -> {
            val actual = fact.metaData[probe.key]
            if (probe.expected == null) actual != null else actual == probe.expected
        }
        is VariantProbeRule.SigningCertSha256In -> {
            val expectedLower = probe.digests.mapTo(HashSet()) { it.lowercase() }
            fact.signingCertSha256s.any { it.lowercase() in expectedLower }
        }
        is VariantProbeRule.DexClassOrStringExists -> {
            val clsOk = probe.className == null || probe.className in fact.dexObservedClasses
            val strOk = probe.stringLiteral == null || probe.stringLiteral in fact.dexObservedStrings
            clsOk && strOk
        }
        is VariantProbeRule.VersionNameMatches -> {
            val vn = fact.versionName ?: return false
            try {
                Regex(probe.regex).containsMatchIn(vn)
            } catch (_: Throwable) {
                false
            }
        }
    }

    internal data class VersionRangeEvaluation(
        val status: VersionRangeMatchStatus,
        val matchedRule: IncompatibleVersionRule? = null,
    )

    internal fun evaluateVersionRange(
        range: VersionRangeSpec,
        versionName: String?,
        versionCode: Long?,
        variantId: String?,
    ): VersionRangeEvaluation {
        var firstWarning: IncompatibleVersionRule? = null
        for (rule in range.denylist) {
            if (!matchesRule(rule, versionName, versionCode, variantId)) continue
            if (rule.severity == RuleSeverity.BLOCKING) {
                return VersionRangeEvaluation(VersionRangeMatchStatus.DENYLIST_BLOCKING, rule)
            }
            if (firstWarning == null) firstWarning = rule
        }

        range.minSupported?.takeIf { !it.isEmpty }?.let { min ->
            val meetsMin = FlexibleVersionComparator.satisfiesLowerBound(
                versionName = versionName,
                versionCode = versionCode,
                boundVersionName = min.versionName,
                boundVersionCode = min.versionCode,
                inclusive = min.inclusive,
            )
            if (meetsMin == false) {
                return VersionRangeEvaluation(VersionRangeMatchStatus.BELOW_MIN, null)
            }
        }

        if (firstWarning != null) {
            return VersionRangeEvaluation(VersionRangeMatchStatus.DENYLIST_WARNING, firstWarning)
        }

        range.testedMax?.takeIf { !it.isEmpty }?.let { max ->
            val withinMax = FlexibleVersionComparator.satisfiesUpperBound(
                versionName = versionName,
                versionCode = versionCode,
                boundVersionName = max.versionName,
                boundVersionCode = max.versionCode,
                inclusive = max.inclusive,
            )
            if (withinMax == false) {
                return VersionRangeEvaluation(VersionRangeMatchStatus.ABOVE_TESTED_MAX, null)
            }
            if (withinMax == true) {
                return VersionRangeEvaluation(VersionRangeMatchStatus.IN_TESTED_RANGE, null)
            }
        }

        range.testedMin?.takeIf { !it.isEmpty }?.let { min ->
            val meetsTestedMin = FlexibleVersionComparator.satisfiesLowerBound(
                versionName = versionName,
                versionCode = versionCode,
                boundVersionName = min.versionName,
                boundVersionCode = min.versionCode,
                inclusive = min.inclusive,
            )
            if (meetsTestedMin == true) {
                return VersionRangeEvaluation(VersionRangeMatchStatus.IN_TESTED_RANGE, null)
            }
        }

        return VersionRangeEvaluation(VersionRangeMatchStatus.UNSPECIFIED, null)
    }

    private fun matchesRule(
        rule: IncompatibleVersionRule,
        versionName: String?,
        versionCode: Long?,
        variantId: String?,
    ): Boolean {
        if (rule.variantId != null && rule.variantId != variantId) return false
        var hasCondition = false
        if (!rule.matchPrefix.isNullOrBlank()) {
            hasCondition = true
            val actualName = versionName?.takeIf { it.isNotBlank() } ?: return false
            if (!FlexibleVersionComparator.matchesPattern(actualName, rule.matchPrefix)) return false
        }
        rule.minBound?.takeIf { !it.isEmpty }?.let { min ->
            hasCondition = true
            val ok = FlexibleVersionComparator.satisfiesLowerBound(
                versionName = versionName,
                versionCode = versionCode,
                boundVersionName = min.versionName,
                boundVersionCode = min.versionCode,
                inclusive = min.inclusive,
            )
            if (ok != true) return false
        }
        rule.maxBound?.takeIf { !it.isEmpty }?.let { max ->
            hasCondition = true
            val ok = FlexibleVersionComparator.satisfiesUpperBound(
                versionName = versionName,
                versionCode = versionCode,
                boundVersionName = max.versionName,
                boundVersionCode = max.versionCode,
                inclusive = max.inclusive,
            )
            if (ok != true) return false
        }
        return hasCondition
    }

    private fun collectActiveBehaviorNotes(
        range: VersionRangeSpec,
        versionName: String?,
        versionCode: Long?,
        variantId: String?,
    ): List<String> {
        if (range.behaviorNotes.isEmpty()) return emptyList()
        val result = ArrayList<String>()
        for (item in range.behaviorNotes) {
            if (item.variantId != null && item.variantId != variantId) continue
            val minOk = item.minBound?.takeIf { !it.isEmpty }?.let { min ->
                FlexibleVersionComparator.satisfiesLowerBound(
                    versionName = versionName,
                    versionCode = versionCode,
                    boundVersionName = min.versionName,
                    boundVersionCode = min.versionCode,
                    inclusive = min.inclusive,
                ) == true
            } ?: true
            val maxOk = item.maxBound?.takeIf { !it.isEmpty }?.let { max ->
                FlexibleVersionComparator.satisfiesUpperBound(
                    versionName = versionName,
                    versionCode = versionCode,
                    boundVersionName = max.versionName,
                    boundVersionCode = max.versionCode,
                    inclusive = max.inclusive,
                ) == true
            } ?: true
            if (minOk && maxOk) result.add(item.note)
        }
        return result
    }

    private fun filterUnitStatuses(
        spec: SupportedAppSpec,
        unitStatuses: Map<String, StaticUnitStatus>,
    ): Map<String, StaticUnitStatus> {
        if (spec.linkedHookUnitIds.isEmpty()) return unitStatuses
        val filtered = unitStatuses.filterKeys { it in spec.linkedHookUnitIds }
        return filtered.ifEmpty { unitStatuses }
    }

    private fun formatVersion(fact: InstalledAppFact): String {
        val name = fact.versionName?.takeIf { it.isNotBlank() } ?: "?"
        return if (fact.longVersionCode != null && fact.longVersionCode > 0L) {
            "v$name (${fact.longVersionCode})"
        } else {
            "v$name"
        }
    }

    private fun buildLayer1Summary(
        fact: InstalledAppFact,
        variant: AppVariantSpec?,
        versionEval: VersionRangeEvaluation,
        sdkInt: Int,
        minSdk: Int,
    ): String {
        val ver = formatVersion(fact)
        val variantTag = variant?.let { " · ${it.displayLabel}" }.orEmpty()
        val statusTag = when {
            sdkInt < minSdk -> "System version below SDK $minSdk"
            versionEval.status == VersionRangeMatchStatus.IN_TESTED_RANGE -> "Within verified range"
            versionEval.status == VersionRangeMatchStatus.ABOVE_TESTED_MAX -> "Above verified limit"
            versionEval.status == VersionRangeMatchStatus.BELOW_MIN -> "Below minimum supported version"
            versionEval.status == VersionRangeMatchStatus.DENYLIST_BLOCKING -> "Matches a known incompatible version"
            versionEval.status == VersionRangeMatchStatus.DENYLIST_WARNING -> "Known version limitation applies"
            else -> "Installed"
        }
        return "$ver$variantTag · $statusTag"
    }

    private fun buildLayer2Summary(spec: SupportedAppSpec, scan: StaticScanFact): String {
        if (!spec.requiresLsposedScope) return "Non-Hook dependency (no bytecode scan needed)"
        if (scan.isScanning) return "DexKit static scan in progress…"
        if (!scan.scanned) return "Pending DexKit static scan"
        if (scan.scanMode == ScanMode.REFLECT_ONLY_FALLBACK) {
            return when (scan.scanFallbackReason) {
                ScanFallbackReason.DEX_STRIPPED_APK -> "Precompiled system package; using runtime reflection verification"
                ScanFallbackReason.APK_UNREADABLE -> "APK cannot be read directly; falling back to runtime reflection verification"
                else -> "Falling back to runtime reflection verification"
            }
        }
        val relevant = filterUnitStatuses(spec, scan.unitStatuses)
        if (relevant.isEmpty()) return "No declarative DexKit units covered yet"
        val ok = relevant.values.count { it == StaticUnitStatus.AVAILABLE }
        val degraded = relevant.values.count { it == StaticUnitStatus.DEGRADED }
        val bad = relevant.values.count {
            it == StaticUnitStatus.INCOMPATIBLE_STATIC || it == StaticUnitStatus.SDK_UNSUPPORTED
        }
        return when {
            bad > 0 -> "DexKit scan error: $bad/${relevant.size} units incompatible"
            degraded > 0 -> "DexKit scan degraded: $ok/${relevant.size} healthy, $degraded degraded"
            else -> "DexKit static scan all passed ($ok/${relevant.size} units)"
        }
    }

    private fun buildLayer3Summary(spec: SupportedAppSpec, runtime: RuntimeTelemetryFact): String {
        if (!spec.requiresLsposedScope) return "No LSPosed scope needed"
        if (runtime.trippedUnitIds.isNotEmpty()) {
            return "Runtime circuit breaker (${runtime.trippedUnitIds.size} units disabled protectively)"
        }
        return when (runtime.inLspScope) {
            false -> "LSPosed scope unchecked"
            true -> if (runtime.runtimeObservedUnits > 0) {
                "Scope checked · runtime reported ${runtime.runtimeInstalledHooks} hooks"
            } else {
                "Scope checked · waiting for host process report"
            }
            null -> if (runtime.moduleActive) {
                "Module active (scope state unknown)"
            } else {
                "LSPosed moduleNot activated"
            }
        }
    }
}
