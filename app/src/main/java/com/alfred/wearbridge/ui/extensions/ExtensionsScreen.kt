package com.alfred.wearbridge.ui.extensions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.compat.HookAvailabilityState
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ModuleNavigationRow
import com.alfred.wearbridge.ui.components.PageContainer
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Unlock

/** Secondary module pages under the Ecosystem & Health ("Ecosystem") tab. */
enum class EcologyModule(val title: String) {
    WEARABLE_UNLOCK("Galaxy Wearable and watch plug-in"),
    HEALTH_UNLOCK("Samsung Health and Wellness Monitor"),
    SPAY_UNLOCK("Samsung smart card"),
    HEALTH_BRIDGE("health data bridge"),
    COMPANION_TOOLS("Watch Eco Tools"),
    WATCH_PLUGIN("Watch plug-in"),
}

/**
 * Ecosystem & Health ("Ecosystem") two-level screen:
 * - Level 1 (`activeModule == null`): grouped module directory (Unlocks + Bridge & Watch Tools)
 * - Level 2 (`activeModule != null`): dedicated module detail page
 */
@Composable
fun ExtensionsScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onInspectCompatPackage: (String) -> Unit = {},
    activeModule: EcologyModule? = null,
    onOpenModule: (EcologyModule) -> Unit = {},
) {
    // Lazily load Health Bridge dump/queue summary when user enters the Health Bridge page
    LaunchedEffect(activeModule, state.isRootGranted) {
        if (activeModule == EcologyModule.HEALTH_BRIDGE &&
            state.isRootGranted &&
            !state.healthBridge.isLoadingSummary &&
            !state.healthBridge.hasDump &&
            state.healthBridge.lastImportResult == null
        ) {
            onAction(AppUiAction.RefreshHealthSummary)
        }
    }

    AnimatedContent(
        targetState = activeModule,
        transitionSpec = {
            if (targetState != null && initialState == null) {
                (slideInHorizontally(initialOffsetX = { it / 5 }) + fadeIn()) togetherWith
                    (slideOutHorizontally(targetOffsetX = { -it / 10 }) + fadeOut())
            } else if (targetState == null && initialState != null) {
                (slideInHorizontally(initialOffsetX = { -it / 10 }) + fadeIn()) togetherWith
                    (slideOutHorizontally(targetOffsetX = { it / 5 }) + fadeOut())
            } else {
                fadeIn() togetherWith fadeOut()
            }
        },
        label = "extensions_module_nav",
    ) { module ->
        if (module == null) {
            EcologyModulesHub(
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onOpenModule = onOpenModule,
            )
        } else {
            EcologyModuleDetailPage(
                module = module,
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onAction = onAction,
                onInspectCompatPackage = onInspectCompatPackage,
            )
        }
    }
}

@Composable
private fun EcologyModulesHub(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onOpenModule: (EcologyModule) -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val config = state.config
    val health = state.healthBridge
    val plugin = state.watchPlugin
    val pluginUpdate = state.watchPluginUpdate

    val wearableCount = listOf(
        config.watchVendorSpoof,
        config.wearableDeviceUnlock,
        config.wearableRegionUnlock,
    ).count { it }
    val pluginCompatAlert = state.hookCompat
        .packageSummary(state.environment.report.pluginPackage)
        ?.takeIf { it.installed && it.autoDisabledCount > 0 }
        ?.autoDisabledCount ?: 0

    val healthUnlockCount = listOf(
        config.shmRegionUnlock,
        config.unlockShmAgeGate,
        config.shealthRegionUnlock,
        config.unlockSHealthAdvanced,
    ).count { it }
    val shealthCompat = state.hookCompat.packageSummary(PackageNames.SHEALTH)
    val shmCompat = state.hookCompat.packageSummary(PackageNames.SHM)
    val healthUnlockAlert = (shealthCompat?.autoDisabledCount ?: 0) + (shmCompat?.autoDisabledCount ?: 0)

    val spayCount = listOf(
        config.spayUpdateCheckDisabled,
        config.spaySkipAccountCheck,
    ).count { it }
    val spayCompatAlert = state.hookCompat
        .packageSummary(PackageNames.SPAY_GEAR)
        ?.takeIf { it.installed && it.autoDisabledCount > 0 }
        ?.autoDisabledCount ?: 0

    val totalEnabledUnlocks = state.enabledUnlockCount
    val totalUnlocks = state.totalUnlockCount

    val healthBridgeCompatWarning = config.miHealthSync && hasEcologyCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(SyncConfig.KEY_MI_HEALTH_SYNC),
    )
    val healthBridgeError = (config.miHealthSync &&
        (health.lastImportOk == false || health.lastAutoSyncOk == false)) || healthBridgeCompatWarning
    val healthBridgeStatus = when {
        healthBridgeCompatWarning -> "Compatibility exception"
        healthBridgeError -> "Abnormal"
        config.miHealthSync && config.healthAutoSync -> "automatic silence"
        config.miHealthSync -> "manual only"
        else -> "Not turned on"
    }
    val healthBridgeSummary = when {
        !config.miHealthSync -> "Support ${state.totalHealthCategoryCount}-like Samsung Health synchronization to Xiaomi Health"
        healthBridgeError -> "Recent synchronization exceptions, click to troubleshoot"
        health.totalQueueRecords > 0 -> "${health.totalQueueRecords} records to be synchronized"
        else -> "${state.totalHealthCategoryCount} Health-like data bridge is ready"
    }

    val recorderEnabled = config.voiceRecorderEnhanceEnabled || config.voiceRecorderMiImport
    val companionActiveCount = listOf(
        recorderEnabled,
        config.cameraControllerEnabled,
    ).count { it }
    val companionCompatWarning = hasEcologyCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(
            SyncConfig.KEY_VOICE_RECORDER_ENHANCE_ENABLED,
            SyncConfig.KEY_VOICE_RECORDER_MI_IMPORT,
            SyncConfig.KEY_CAMERA_CONTROLLER_ENABLED,
        ),
    )
    val companionStatus = when {
        state.watchApkInstall.isBusy -> "Pushing"
        companionCompatWarning -> "Compatibility exception"
        companionActiveCount > 0 -> "$companionActiveCount/2"
        else -> "Not turned on"
    }

    val watchPluginStatus = when {
        plugin.securityError != null -> "Verification failed"
        plugin.executing -> "Executing"
        plugin.connected -> "Verified connection"
        pluginUpdate.hasUpdate -> "There is an update"
        else -> "Not connected"
    }
    val watchPluginSummary = when {
        plugin.securityError != null -> plugin.securityError
        plugin.connected && plugin.model.isNotBlank() -> buildString {
            append(plugin.model)
            if (plugin.appVersion.isNotBlank()) {
                append(" / v")
                append(plugin.appVersion.removePrefix("v").removePrefix("V"))
            }
        }
        pluginUpdate.hasUpdate && pluginUpdate.latestRelease != null ->
            "New version ${pluginUpdate.latestRelease.tag} found"
        else -> "Health unlocking, OTA protection, silent packaging and watch toolbox"
    }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
    ) {
        item(key = "group_unlocks") {
            Column {
                SectionHeader(
                    title = "Samsung Ecological Unlock",
                    badgeText = "$totalEnabledUnlocks/$totalUnlocks unlocked",
                    badgeContentColor = if (totalEnabledUnlocks > 0) colors.primary else colors.inkTertiary,
                    badgeContainerColor = if (totalEnabledUnlocks > 0) colors.primaryContainer else colors.well,
                )
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = EcologyModule.WEARABLE_UNLOCK.title,
                        summary = "Watch manufacturer disguise, device and region unlocking",
                        icon = MiuixIcons.Unlock,
                        statusText = if (pluginCompatAlert > 0) "$pluginCompatAlert disabled" else "$wearableCount/3",
                        active = wearableCount > 0 && pluginCompatAlert == 0,
                        danger = pluginCompatAlert > 0,
                        onClick = { onOpenModule(EcologyModule.WEARABLE_UNLOCK) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = EcologyModule.HEALTH_UNLOCK.title,
                        summary = "ECG/Blood Pressure, Age Restriction and Samsung Health Advanced Unlocking",
                        icon = MiuixIcons.Favorites,
                        statusText = if (healthUnlockAlert > 0) "$healthUnlockAlert disabled" else "$healthUnlockCount/4",
                        active = healthUnlockCount > 0 && healthUnlockAlert == 0,
                        danger = healthUnlockAlert > 0,
                        onClick = { onOpenModule(EcologyModule.HEALTH_UNLOCK) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = EcologyModule.SPAY_UNLOCK.title,
                        summary = "Remove update detection, account login repair and database initialization",
                        icon = MiuixIcons.Layers,
                        statusText = if (spayCompatAlert > 0) "$spayCompatAlert disabled" else "$spayCount/2",
                        active = spayCount > 0 && spayCompatAlert == 0,
                        danger = spayCompatAlert > 0,
                        onClick = { onOpenModule(EcologyModule.SPAY_UNLOCK) },
                    )
                }
            }
        }

        item(key = "group_bridge_tools") {
            Column {
                SectionHeader(title = "Health Bridge and Watch Tools")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = EcologyModule.HEALTH_BRIDGE.title,
                        summary = healthBridgeSummary,
                        icon = MiuixIcons.Favorites,
                        statusText = healthBridgeStatus,
                        active = config.miHealthSync && !healthBridgeError,
                        warning = healthBridgeError,
                        onClick = { onOpenModule(EcologyModule.HEALTH_BRIDGE) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = EcologyModule.COMPANION_TOOLS.title,
                        summary = "Install APK, audio recording enhancement and remote camera without wireless debugging",
                        icon = MiuixIcons.GridView,
                        statusText = companionStatus,
                        active = (companionActiveCount > 0 || state.watchApkInstall.isBusy) && !companionCompatWarning,
                        warning = companionCompatWarning,
                        onClick = { onOpenModule(EcologyModule.COMPANION_TOOLS) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = EcologyModule.WATCH_PLUGIN.title,
                        summary = watchPluginSummary,
                        icon = MiuixIcons.Link,
                        statusText = watchPluginStatus,
                        active = (plugin.connected || plugin.executing) && plugin.securityError == null,
                        warning = pluginUpdate.hasUpdate && !plugin.connected && plugin.securityError == null,
                        danger = plugin.securityError != null,
                        onClick = { onOpenModule(EcologyModule.WATCH_PLUGIN) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EcologyModuleDetailPage(
    module: EcologyModule,
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onInspectCompatPackage: (String) -> Unit,
) {
    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
    ) {
        item(key = "ecology_module_${module.name}") {
            when (module) {
                EcologyModule.WEARABLE_UNLOCK -> WearableUnlockSection(
                    state = state,
                    onAction = onAction,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                EcologyModule.HEALTH_UNLOCK -> HealthUnlockSection(
                    state = state,
                    onAction = onAction,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                EcologyModule.SPAY_UNLOCK -> SpayUnlockSection(
                    state = state,
                    onAction = onAction,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                EcologyModule.HEALTH_BRIDGE -> HealthBridgeSection(
                    state = state,
                    onAction = onAction,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                EcologyModule.COMPANION_TOOLS -> CompanionToolsSection(
                    state = state,
                    onAction = onAction,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                EcologyModule.WATCH_PLUGIN -> WatchPluginCard(
                    state = state,
                    onAction = onAction,
                )
            }
        }
    }
}

private fun hasEcologyCompatWarning(
    compat: HookCompatUiState,
    switchKeys: List<String>,
): Boolean = switchKeys.any { key ->
    val st = compat.featureForSwitchKey(key)?.summary?.state
    st == HookAvailabilityState.INCOMPATIBLE_STATIC ||
        st == HookAvailabilityState.RUNTIME_FAILED ||
        st == HookAvailabilityState.DEGRADED
}
