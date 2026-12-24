package com.alfred.wearbridge.ui.compat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.compat.adaptation.AppAdaptationEvaluation
import com.alfred.wearbridge.core.compat.adaptation.AppAdaptationState
import com.alfred.wearbridge.core.compat.adaptation.HostPlatform
import com.alfred.wearbridge.core.compat.adaptation.RequirementTier
import com.alfred.wearbridge.core.compat.adaptation.VersionRangeMatchStatus
import com.alfred.wearbridge.data.compat.AppAdaptationUiState
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SegmentedTabBar
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.TonalWell
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Share

private enum class AdaptationFilter(val label: String) {
    ALL("All"),
    ISSUES("Action needed"),
    INSTALLED("Installed only"),
}

/**
 * Unified "Supported Software Adaptation Range & Current Device Status" matrix section.
 *
 * Highlights side-by-side comparison of **installed version** vs **supported adaptation range**
 * for every visible app, renders all 14 fused [AppAdaptationState] statuses, collapses uninstalled
 * sibling watch plugins automatically, and keeps non-Xiaomi devices completely free of Xiaomi clutter.
 */
@Composable
fun SupportedAppMatrixSection(
    adaptation: AppAdaptationUiState,
    hookCompat: HookCompatUiState,
    isModuleActive: Boolean,
    onAction: (AppUiAction) -> Unit,
    onInspectApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var expandSiblingPlugins by rememberSaveable { mutableStateOf(false) }

    val selectedFilter = AdaptationFilter.entries[filterIndex.coerceIn(0, AdaptationFilter.entries.lastIndex)]
    val visibleAll = adaptation.visibleEvaluations
    val issueTotal = adaptation.issueCount
    val installedTotal = visibleAll.count { it.installed }

    val filterTabs = listOf(
        "All (${adaptation.totalCount})",
        if (issueTotal > 0) "Action needed ($issueTotal)" else "Action needed",
        "Installed ($installedTotal)",
    )

    fun matchesFilter(eval: AppAdaptationEvaluation): Boolean = when (selectedFilter) {
        AdaptationFilter.ALL -> true
        AdaptationFilter.ISSUES -> isActionableState(eval.state)
        AdaptationFilter.INSTALLED -> eval.installed
    }

    val pluginGroup = adaptation.watchPluginGroup
    val installedPlugins = pluginGroup.filter { it.installed }
    val siblingPlugins = pluginGroup.filter { it.state == AppAdaptationState.NOT_INSTALLED_SIBLING }
    val primaryPlugins = if (selectedFilter == AdaptationFilter.ALL && installedPlugins.isNotEmpty()) {
        pluginGroup.filter { it.state != AppAdaptationState.NOT_INSTALLED_SIBLING }
    } else {
        pluginGroup.filter(::matchesFilter)
    }

    val samsungGroup = adaptation.samsungEcosystemGroup.filter(::matchesFilter)
    val systemOemGroup = adaptation.systemAndOemGroup
        .filter { it.state != AppAdaptationState.NOT_INSTALLED_SIBLING }
        .filter(::matchesFilter)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.SectionGap),
    ) {
        SegmentedTabBar(
            tabs = filterTabs,
            selectedIndex = filterIndex,
            onSelect = { filterIndex = it },
        )

        val anyGroupVisible = primaryPlugins.isNotEmpty() ||
            samsungGroup.isNotEmpty() ||
            systemOemGroup.isNotEmpty()

        if (!anyGroupVisible) {
            SurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = when (selectedFilter) {
                        AdaptationFilter.ISSUES -> "All visible apps are adapted; nothing needs attention"
                        AdaptationFilter.INSTALLED -> "No installed adapted apps detected yet"
                        AdaptationFilter.ALL -> "Loading app adaptation list…"
                    },
                    style = type.cardSummary,
                    color = colors.inkSecondary,
                )
            }
        }

        // Group 1: Watch Plugins (5-choose-1 required)
        if (primaryPlugins.isNotEmpty()) {
            val installedCount = installedPlugins.size
            val badgeText = when {
                installedCount > 0 -> "$installedCount installed"
                else -> "Required plug-in missing"
            }
            val badgeFg = if (installedCount > 0) colors.onSuccessContainer else colors.onDangerContainer
            val badgeBg = if (installedCount > 0) colors.successContainer else colors.dangerContainer

            Column {
                SectionHeader(
                    title = "Watch plug-in (required · pick one)",
                    subtitle = "Install the plug-in for your watch model and select its scope in LSPosed",
                    badgeText = badgeText,
                    badgeContentColor = badgeFg,
                    badgeContainerColor = badgeBg,
                )
                Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
                SurfaceCard {
                    primaryPlugins.forEachIndexed { idx, eval ->
                        if (idx > 0) CardDivider()
                        SupportedAppRow(
                            evaluation = eval,
                            isScanning = hookCompat.packageSummary(eval.spec.packageName)?.isScanning == true,
                            isModuleActive = isModuleActive,
                            onRequestScope = { onAction(AppUiAction.RequestLspScope(eval.spec.packageName)) },
                            onClick = { onInspectApp(eval.appId) },
                        )
                    }

                    if (selectedFilter == AdaptationFilter.ALL &&
                        installedPlugins.isNotEmpty() &&
                        siblingPlugins.isNotEmpty()
                    ) {
                        CardDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    expandSiblingPlugins = !expandSiblingPlugins
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (expandSiblingPlugins) {
                                    "Hide other supported watch plug-ins (${siblingPlugins.size})"
                                } else {
                                    "Show other supported watch plug-ins (${siblingPlugins.size})"
                                },
                                modifier = Modifier.weight(1f),
                                style = type.label,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = if (expandSiblingPlugins) {
                                    MiuixIcons.ExpandLess
                                } else {
                                    MiuixIcons.ExpandMore
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.inkTertiary,
                            )
                        }
                        AnimatedVisibility(visible = expandSiblingPlugins) {
                            Column {
                                siblingPlugins.forEach { sibling ->
                                    CardDivider()
                                    SupportedAppRow(
                                        evaluation = sibling,
                                        isScanning = false,
                                        isModuleActive = isModuleActive,
                                        onRequestScope = {},
                                        onClick = { onInspectApp(sibling.appId) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Group 2: Samsung Ecosystem & WatchLink Wear Companion
        if (samsungGroup.isNotEmpty()) {
            val installedInGroup = samsungGroup.count { it.installed }
            Column {
                SectionHeader(
                    title = "Samsung wearable ecosystem & watch companion",
                    subtitle = "Core apps and on-demand feature unlock components; tap any item to view version requirements",
                    badgeText = "$installedInGroup/${samsungGroup.size} installed",
                    badgeContentColor = colors.inkSecondary,
                    badgeContainerColor = colors.well,
                )
                Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
                SurfaceCard {
                    samsungGroup.forEachIndexed { idx, eval ->
                        if (idx > 0) CardDivider()
                        SupportedAppRow(
                            evaluation = eval,
                            isScanning = eval.spec.platform == HostPlatform.PHONE_ANDROID &&
                                hookCompat.packageSummary(eval.spec.packageName)?.isScanning == true,
                            isModuleActive = isModuleActive,
                            onRequestScope = { onAction(AppUiAction.RequestLspScope(eval.spec.packageName)) },
                            onClick = { onInspectApp(eval.appId) },
                        )
                    }
                }
            }
        }

        // Group 3: Platform System Integrations & Applicable OEM Extensions
        if (systemOemGroup.isNotEmpty()) {
            val installedInGroup = systemOemGroup.count { it.installed }
            Column {
                SectionHeader(
                    title = "System integrations & optional extensions",
                    subtitle = if (adaptation.romProfile.isXiaomiRom) {
                        "System services and integration components applicable to this device"
                    } else {
                        "Showing only system services and installed extensions applicable to this system"
                    },
                    badgeText = "$installedInGroup/${systemOemGroup.size} installed",
                    badgeContentColor = colors.inkSecondary,
                    badgeContainerColor = colors.well,
                )
                Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
                SurfaceCard {
                    systemOemGroup.forEachIndexed { idx, eval ->
                        if (idx > 0) CardDivider()
                        SupportedAppRow(
                            evaluation = eval,
                            isScanning = hookCompat.packageSummary(eval.spec.packageName)?.isScanning == true,
                            isModuleActive = isModuleActive,
                            onRequestScope = { onAction(AppUiAction.RequestLspScope(eval.spec.packageName)) },
                            onClick = { onInspectApp(eval.appId) },
                        )
                    }
                }
            }
        }

        // Footer capability notes + batch diagnostic actions
        if (adaptation.notes.isNotEmpty()) {
            SurfaceCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Info,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = colors.primary,
                        )
                        Text(
                            text = "No extra install notes",
                            style = type.label.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.inkPrimary,
                        )
                    }
                    adaptation.notes.forEachIndexed { idx, note ->
                        if (idx > 0) CardDivider(inset = 0.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = note.title,
                                style = type.caption.copy(fontWeight = FontWeight.Medium),
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = note.summary,
                                style = type.caption,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Batch scan & diagnostic footer card
        SurfaceCard {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ActionChip(
                    text = if (hookCompat.isScanningAny) "Scanning…" else "Rescan bytecode",
                    icon = MiuixIcons.Refresh,
                    prominent = true,
                    enabled = !hookCompat.isScanningAny,
                    accentColor = colors.primary,
                    onClick = { onAction(AppUiAction.ScanAllCompat(force = true)) },
                )
                ActionChip(
                    text = "Export diagnostic report",
                    icon = MiuixIcons.Share,
                    accentColor = colors.inkSecondary,
                    onClick = { onAction(AppUiAction.ExportCompatDiagnostics(null)) },
                )
                ActionChip(
                    text = "Copy summary",
                    icon = MiuixIcons.Copy,
                    accentColor = colors.inkSecondary,
                    onClick = { onAction(AppUiAction.CopyCompatDiagnosticsSummary(null)) },
                )
            }
            if (adaptation.catalogVersion.isNotBlank()) {
                CardDivider()
                Text(
                    text = "Adaptation baseline ${adaptation.catalogVersion} · Tap any app to view the detailed version range and three-layer checks",
                    style = type.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * Compact core adaptation card for `SetupScreen` so fresh installs never render a blank box:
 * shows required base apps (Galaxy Wearable + installed/available watch plugin) plus any already
 * installed applicable companion apps.
 */
@Composable
fun SetupCoreAppsCard(
    adaptation: AppAdaptationUiState,
    hookCompat: HookCompatUiState,
    isModuleActive: Boolean,
    onAction: (AppUiAction) -> Unit,
    onInspectApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    val items = buildList {
        val plugins = adaptation.watchPluginGroup
        val installedPlugins = plugins.filter { it.installed }
        if (installedPlugins.isNotEmpty()) {
            addAll(installedPlugins)
        } else {
            // Show primary Watch8+/Ultra plugin as the required install anchor on cold start.
            plugins.firstOrNull()?.let(::add)
        }
        adaptation.samsungEcosystemGroup.forEach { eval ->
            if (eval.spec.tier == RequirementTier.REQUIRED || eval.installed) {
                add(eval)
            }
        }
        adaptation.systemAndOemGroup.forEach { eval ->
            if (eval.installed && eval.state != AppAdaptationState.NOT_INSTALLED_SIBLING) {
                add(eval)
            }
        }
    }.distinctBy { it.appId }

    val issueCount = items.count { isActionableState(it.state) }
    val (badgeText, badgeFg, badgeBg) = when {
        hookCompat.isScanningAny -> Triple("Scanning…", colors.onPrimaryContainer, colors.primaryContainer)
        issueCount > 0 -> Triple("$issueCount items to resolve", colors.onWarningContainer, colors.warningContainer)
        items.isNotEmpty() -> Triple("All good", colors.onSuccessContainer, colors.successContainer)
        else -> Triple("To be tested", colors.inkSecondary, colors.well)
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Core apps & adaptation status",
            subtitle = "Tap any item to view the supported version range and troubleshooting actions",
            badgeText = badgeText,
            badgeContentColor = badgeFg,
            badgeContainerColor = badgeBg,
        )
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            if (items.isEmpty()) {
                Text(
                    text = "Loading app adaptation list…",
                    style = type.cardSummary,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                items.forEachIndexed { idx, eval ->
                    if (idx > 0) CardDivider()
                    SupportedAppRow(
                        evaluation = eval,
                        isScanning = eval.spec.platform == HostPlatform.PHONE_ANDROID &&
                            hookCompat.packageSummary(eval.spec.packageName)?.isScanning == true,
                        isModuleActive = isModuleActive,
                        onRequestScope = { onAction(AppUiAction.RequestLspScope(eval.spec.packageName)) },
                        onClick = { onInspectApp(eval.appId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportedAppRow(
    evaluation: AppAdaptationEvaluation,
    isScanning: Boolean,
    isModuleActive: Boolean,
    onRequestScope: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val spec = evaluation.spec
    val pill = adaptationStatePillStyle(
        state = evaluation.state,
        requiresLsposedScope = spec.requiresLsposedScope,
    )

    val activeRange = spec.variants
        .firstOrNull { it.variantId == evaluation.detectedVariantId }
        ?.versionRangeOverride
        ?: spec.versionRange
    val rangeText = activeRange.displaySummary()

    val installedText = when {
        spec.platform == HostPlatform.WEAR_OS && evaluation.state == AppAdaptationState.WATCH_NOT_CONNECTED ->
            evaluation.installedVersionName?.takeIf { it.isNotBlank() }?.let { "Last v$it" } ?: "Watch not connected"
        evaluation.installed && !evaluation.installedVersionName.isNullOrBlank() ->
            "Installed v${evaluation.installedVersionName}"
        evaluation.installed -> "Installed"
        else -> "Not installed"
    }

    val versionTagColor = when (evaluation.versionMatchStatus) {
        VersionRangeMatchStatus.BELOW_MIN,
        VersionRangeMatchStatus.DENYLIST_BLOCKING,
        -> colors.danger
        VersionRangeMatchStatus.DENYLIST_WARNING -> colors.warning
        VersionRangeMatchStatus.ABOVE_TESTED_MAX -> colors.teal
        else -> if (evaluation.installed) colors.inkPrimary else colors.inkTertiary
    }

    val tierTag = when (spec.tier) {
        RequirementTier.REQUIRED -> "required"
        RequirementTier.REQUIRED_FAMILY_ANY -> "Pick one"
        RequirementTier.ROM_ENHANCEMENT -> "System enhancement"
        RequirementTier.INFO_REFERENCE -> "Reference"
        RequirementTier.FEATURE_OPTIONAL -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WearBridgeTokens.RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1: App title + status pill + chevron
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = spec.displayName,
                        modifier = Modifier.weight(1f, fill = false),
                        style = type.rowTitle,
                        color = if (evaluation.installed ||
                            evaluation.state == AppAdaptationState.NOT_INSTALLED_REQUIRED
                        ) {
                            colors.inkPrimary
                        } else {
                            colors.inkSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tierTag != null) {
                        val isReq = spec.tier == RequirementTier.REQUIRED ||
                            spec.tier == RequirementTier.REQUIRED_FAMILY_ANY
                        MicroBadge(
                            text = tierTag,
                            contentColor = if (isReq) colors.onPrimaryContainer else colors.inkSecondary,
                            containerColor = if (isReq) colors.primaryContainer else colors.well,
                        )
                    }
                }
            }

            if (isScanning) {
                InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
            } else {
                StatusPill(
                    text = pill.label,
                    contentColor = pill.fg,
                    containerColor = pill.bg,
                    dotColor = pill.dot,
                )
            }

            Icon(
                imageVector = MiuixIcons.ChevronForward,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = colors.inkTertiary,
            )
        }

        // Row 2: Prominent installed version vs adaptation range comparison well
        TonalWell(
            cornerRadius = WearBridgeTokens.ChipRadius,
            containerColor = colors.well.copy(alpha = if (colors.isDark) 0.72f else 0.75f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = installedText,
                    style = type.monoMeta.copy(fontWeight = FontWeight.SemiBold),
                    color = versionTagColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 11.dp)
                        .background(colors.divider),
                )
                Text(
                    text = "Adapts $rangeText",
                    modifier = Modifier.weight(1f),
                    style = type.monoMeta,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Row 3: Variant badge / actionable hint / quick scope button
        val hasVariant = !evaluation.detectedVariantLabel.isNullOrBlank()
        val showReason = !evaluation.reason.isNullOrBlank() &&
            evaluation.state != AppAdaptationState.COMPATIBLE_VERIFIED &&
            evaluation.state != AppAdaptationState.NOT_INSTALLED_OPTIONAL &&
            evaluation.state != AppAdaptationState.NOT_INSTALLED_SIBLING
        val showQuickScope = evaluation.state == AppAdaptationState.MISSING_LSPOSED_SCOPE &&
            isModuleActive &&
            spec.requiresLsposedScope

        if (hasVariant || showReason || showQuickScope) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                evaluation.detectedVariantLabel?.takeIf { it.isNotBlank() }?.let { variantLabel ->
                    val isUnsupported = evaluation.state == AppAdaptationState.UNSUPPORTED_VARIANT
                    MicroBadge(
                        text = variantLabel,
                        contentColor = if (isUnsupported) colors.onWarningContainer else colors.onTealContainer,
                        containerColor = if (isUnsupported) colors.warningContainer else colors.tealContainer,
                    )
                }
                if (showReason) {
                    Text(
                        text = evaluation.reason.orEmpty(),
                        style = type.caption,
                        color = when (evaluation.state) {
                            AppAdaptationState.INCOMPATIBLE_VERSION,
                            AppAdaptationState.INCOMPATIBLE_BYTECODE,
                            AppAdaptationState.RUNTIME_CIRCUIT_OPEN,
                            AppAdaptationState.NOT_INSTALLED_REQUIRED,
                            -> colors.danger
                            AppAdaptationState.MISSING_LSPOSED_SCOPE,
                            AppAdaptationState.COMPATIBLE_DEGRADED,
                            AppAdaptationState.UNSUPPORTED_VARIANT,
                            -> colors.warning
                            else -> colors.inkSecondary
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showQuickScope) {
                    ActionChip(
                        text = "request scope",
                        accentColor = colors.warning,
                        onClick = onRequestScope,
                    )
                }
            }
        }
    }
}

private fun isActionableState(state: AppAdaptationState): Boolean = when (state) {
    AppAdaptationState.NOT_INSTALLED_REQUIRED,
    AppAdaptationState.INCOMPATIBLE_VERSION,
    AppAdaptationState.INCOMPATIBLE_BYTECODE,
    AppAdaptationState.RUNTIME_CIRCUIT_OPEN,
    AppAdaptationState.UNSUPPORTED_VARIANT,
    AppAdaptationState.MISSING_LSPOSED_SCOPE,
    AppAdaptationState.COMPATIBLE_DEGRADED,
    -> true

    else -> false
}

/** Semantic pill styling covering all 14 [AppAdaptationState] states using WearBridgeColors tokens. */
@Composable
internal fun adaptationStatePillStyle(
    state: AppAdaptationState,
    requiresLsposedScope: Boolean = true,
): CompatPillStyle {
    val colors = WearBridgeTheme.colors
    return when (state) {
        AppAdaptationState.COMPATIBLE_VERIFIED -> CompatPillStyle(
            label = if (requiresLsposedScope) "Fully adapted" else "Version adapted",
            fg = colors.onSuccessContainer,
            bg = colors.successContainer,
            dot = colors.success,
        )

        AppAdaptationState.COMPATIBLE_BEYOND_TESTED -> CompatPillStyle(
            label = "Usable beyond tested",
            fg = colors.onTealContainer,
            bg = colors.tealContainer,
            dot = colors.teal,
        )

        AppAdaptationState.COMPATIBLE_DEGRADED -> CompatPillStyle(
            label = "partial downgrade",
            fg = colors.onWarningContainer,
            bg = colors.warningContainer,
            dot = colors.warning,
        )

        AppAdaptationState.PENDING_VERIFICATION -> CompatPillStyle(
            label = "To be scanned",
            fg = colors.onPrimaryContainer,
            bg = colors.primaryContainer,
            dot = colors.primary,
        )

        AppAdaptationState.MISSING_LSPOSED_SCOPE -> CompatPillStyle(
            label = "Scope needed",
            fg = colors.onWarningContainer,
            bg = colors.warningContainer,
            dot = colors.warning,
        )

        AppAdaptationState.UNSUPPORTED_VARIANT -> CompatPillStyle(
            label = "Unsupported variant",
            fg = colors.onWarningContainer,
            bg = colors.warningContainer,
            dot = colors.warning,
        )

        AppAdaptationState.INCOMPATIBLE_VERSION -> CompatPillStyle(
            label = "Version incompatible",
            fg = colors.onDangerContainer,
            bg = colors.dangerContainer,
            dot = colors.danger,
        )

        AppAdaptationState.INCOMPATIBLE_BYTECODE -> CompatPillStyle(
            label = "Bytecode incompatible",
            fg = colors.onDangerContainer,
            bg = colors.dangerContainer,
            dot = colors.danger,
        )

        AppAdaptationState.RUNTIME_CIRCUIT_OPEN -> CompatPillStyle(
            label = "Abnormal fuse",
            fg = colors.onDangerContainer,
            bg = colors.dangerContainer,
            dot = colors.danger,
        )

        AppAdaptationState.NOT_INSTALLED_REQUIRED -> CompatPillStyle(
            label = "Required missing",
            fg = colors.onDangerContainer,
            bg = colors.dangerContainer,
            dot = colors.danger,
        )

        AppAdaptationState.WATCH_NOT_CONNECTED -> CompatPillStyle(
            label = "Watch not connected",
            fg = colors.inkSecondary,
            bg = colors.well,
            dot = null,
        )

        AppAdaptationState.NOT_INSTALLED_OPTIONAL -> CompatPillStyle(
            label = "Not installed",
            fg = colors.inkTertiary,
            bg = colors.well,
            dot = null,
        )

        AppAdaptationState.NOT_INSTALLED_SIBLING -> CompatPillStyle(
            label = "Other model",
            fg = colors.inkTertiary,
            bg = colors.well,
            dot = null,
        )

        AppAdaptationState.NOT_APPLICABLE_ROM -> CompatPillStyle(
            label = "Not applicable",
            fg = colors.inkTertiary,
            bg = colors.well,
            dot = null,
        )
    }
}

/** Human-readable display labels for `affectedFeatureIds` declared in `supported_apps_v1.json`. */
internal fun adaptationFeatureLabel(featureId: String): String = when (featureId) {
    "wearable_device_unlock" -> "Wearable & smart card unlock"
    "camera_controller" -> "Watch remote camera"
    "sleep_dnd_sync" -> "Two-way sleep & DND sync"
    "watch_telemetry" -> "Watch battery & wearing telemetry"
    "wifi_sync" -> "Root Wi-Fi password synchronization"
    "calendar_enhance" -> "Calendar & schedule enhancement"
    "voice_recorder_enhance" -> "Watch recorder high-speed transfer"
    "voice_recorder_mi_import" -> "Auto-import recordings to Xiaomi Recorder"
    "shealth_region_unlock" -> "Samsung Health region unlock"
    "shealth_advanced_unlock" -> "Samsung Health advanced features"
    "health_bridge" -> "21 health data categories bridge"
    "shm_region_unlock" -> "ECG / blood pressure region unlock"
    "shm_age_gate_unlock" -> "SHM Lifting 22-year-old restriction"
    "spay_update_bypass" -> "Smart card update check bypass"
    "spay_account_fix" -> "Smart card China account fix"
    "watchlink_toolkit" -> "Watch-side privilege toolkit"
    "watch_silent_apk_install" -> "Tap-free silent APK install on watch"
    "watch_bt_battery_broadcast" -> "System Bluetooth battery display"
    "watch_device_center_bridge" -> "HyperOS Smart Hub"
    "alarm_sync" -> "Alarm clock two-way synchronization"
    "timer_sync" -> "Countdown two-way sync"
    "world_clock_sync" -> "World clock synchronization"
    else -> featureId
}
