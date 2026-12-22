package com.alfred.wearbridge.ui.system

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.BuildConfig
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ModuleNavigationRow
import com.alfred.wearbridge.ui.components.PageContainer
import com.alfred.wearbridge.ui.components.ScopeInfoSheet
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Update

/** Secondary module pages under the System & Settings ("System") tab. */
enum class SystemModule(val title: String) {
    ENVIRONMENT("Operating environment and permissions"),
    KEEP_ALIVE("Process keep-alive and anti-freeze"),
    WATCH_TELEMETRY("Watch power and status telemetry"),
    WIFI_SYNC("Wi-Fi password synchronization"),
    APPEARANCE("Appearance and themes"),
    ABOUT_UPDATE("About and updates"),
}

/**
 * System & Guardian ("System") two-level screen:
 * - Level 1 (`activeModule == null`): grouped module directory
 * - Level 2 (`activeModule != null`): focused module detail page
 */
@Composable
fun SystemScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onInspectCompatPackage: (String) -> Unit = {},
    activeModule: SystemModule? = null,
    onOpenModule: (SystemModule) -> Unit = {},
) {
    var showScopeSheet by remember { mutableStateOf(false) }

    // Lazily load Root process keep-alive status when entering the Keep-Alive page
    LaunchedEffect(activeModule, state.isRootGranted) {
        if (activeModule == SystemModule.KEEP_ALIVE &&
            state.isRootGranted &&
            !state.keepAlive.hasChecked &&
            !state.keepAlive.isLoading
        ) {
            onAction(AppUiAction.RefreshKeepAliveStatus)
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
        label = "system_module_nav",
    ) { module ->
        if (module == null) {
            SystemModulesHub(
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onAction = onAction,
                onOpenModule = onOpenModule,
            )
        } else {
            SystemModuleDetailPage(
                module = module,
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onAction = onAction,
                onOpenSetup = onOpenSetup,
                onOpenReleaseNotes = onOpenReleaseNotes,
                onInspectCompatPackage = onInspectCompatPackage,
                onOpenScopeSheet = { showScopeSheet = true },
            )
        }
    }

    ScopeInfoSheet(
        show = showScopeSheet,
        hookCompat = state.hookCompat,
        onCopyPackage = { label, pkg ->
            onAction(AppUiAction.CopyText(label, pkg))
        },
        onDismiss = { showScopeSheet = false },
    )
}

@Composable
private fun SystemModulesHub(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenModule: (SystemModule) -> Unit,
) {
    val report = state.environment.report
    val compatDisabled = state.hookCompat.totalAutoDisabledUnits
    val envSummary = when {
        compatDisabled > 0 -> "$compatDisabled Hook compatibility exceptions detected"
        !state.isChecked -> "Checking system permissions, watch plug-in and module status"
        report.allOk -> "All ${report.totalCount} checks passed"
        report.requiredOk -> "Core ready, ${report.totalCount - report.readyCount} recommended optimizations left"
        else -> "Required permissions or modules are not ready, click to troubleshoot"
    }
    val envStatus = when {
        compatDisabled > 0 -> "$compatDisabled disabled"
        state.isChecked -> "${report.readyCount}/${report.totalCount}"
        else -> "Under inspection"
    }

    val ka = state.keepAlive
    val kaActive = state.isRootGranted && ka.config.enabled
    val kaSummary = when {
        !state.isRootGranted -> "Root permission is required to enable anti-kill, anti-freeze and headless startup"
        ka.frozenCount > 0 -> "${ka.frozenCount} frozen targets detected"
        kaActive && ka.totalCount > 0 -> "Core survival ${ka.coreRunningCount}/${ka.coreTargets.size} / OOM hardening ${ka.oomProtectedCount} items"
        kaActive -> "Doze whitelist/active group/OOM hardening"
        else -> "Process anti-killing, scheduled inspections and power saving strategies"
    }
    val kaStatus = when {
        !state.isRootGranted -> "Root required"
        ka.frozenCount > 0 -> "There is a freeze"
        kaActive && ka.totalCount > 0 -> "Guard ${ka.runningCount}/${ka.totalCount}"
        kaActive -> "Guarding"
        else -> "Not turned on"
    }

    val config = state.config
    val telemetry = state.watchTelemetry
    val telemetrySummary = when {
        telemetry.isDisconnected -> "Watch Bluetooth is disconnected"
        telemetry.hasBatteryLevel && telemetry.isCharging -> "Charging ${telemetry.batteryLevel}% / Bluetooth announcements and focus notifications"
        telemetry.hasBatteryLevel -> "Current battery level ${telemetry.batteryLevel}% / Bluetooth Announcement and Fusion Device Center"
        else -> "Real-time battery power, Bluetooth announcement, integrated device center and anti-lost when disconnected"
    }
    val telemetryStatus = when {
        telemetry.isDisconnected -> "Disconnected"
        telemetry.hasBatteryLevel -> "${telemetry.batteryLevel}%"
        config.watchBatteryTelemetry -> "Enabled"
        else -> "Closed"
    }
    val telemetryLowBattery = telemetry.hasBatteryLevel && telemetry.batteryLevel <= 15 && !telemetry.isCharging

    val wifi = state.wifiSync
    val wifiSummary = when {
        !state.isRootGranted -> "Root is required to read the saved personal Wi-Fi configuration of this machine"
        wifi.lastSuccess == true && wifi.lastSyncedCount > 0 -> "${wifi.lastSyncedCount} group Wi-Fi synced to watch"
        wifi.lastSuccess == false -> "Recent sync failed, click to try again"
        else -> "Read the local personal Wi-Fi configuration and push it to the watch"
    }
    val wifiStatus = when {
        wifi.isSyncing -> "Synchronizing"
        wifi.lastSuccess == false -> "Sync failed"
        config.wifiConfigSyncEnabled -> "Already turned on"
        else -> "Closed"
    }

    val availableUpdate = state.update.available
    val aboutSummary = if (availableUpdate != null) {
        "New version ${availableUpdate.tag} found, supports direct download within the app"
    } else {
        "v${BuildConfig.VERSION_NAME} / Update channel and LSPosed scope"
    }
    val aboutStatus = if (availableUpdate != null) {
        "There is an update"
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        isRefreshing = state.environment.isChecking,
        onRefresh = { onAction(AppUiAction.RefreshEnvironment) },
    ) {
        item(key = "group_env_guardian") {
            Column {
                SectionHeader(title = "environment and conservation")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = SystemModule.ENVIRONMENT.title,
                        summary = envSummary,
                        icon = if (report.allOk && compatDisabled == 0) MiuixIcons.Ok else MiuixIcons.Settings,
                        statusText = envStatus,
                        active = state.isChecked && report.requiredOk && compatDisabled == 0,
                        warning = state.isChecked && !report.requiredOk && compatDisabled == 0,
                        danger = compatDisabled > 0,
                        onClick = { onOpenModule(SystemModule.ENVIRONMENT) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = SystemModule.KEEP_ALIVE.title,
                        summary = kaSummary,
                        icon = MiuixIcons.Background,
                        statusText = kaStatus,
                        active = kaActive && ka.frozenCount == 0,
                        warning = !state.isRootGranted || ka.frozenCount > 0,
                        onClick = { onOpenModule(SystemModule.KEEP_ALIVE) },
                    )
                }
            }
        }

        item(key = "group_watch_system") {
            Column {
                SectionHeader(title = "Watch status and connections")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = SystemModule.WATCH_TELEMETRY.title,
                        summary = telemetrySummary,
                        icon = MiuixIcons.Link,
                        statusText = telemetryStatus,
                        active = config.watchBatteryTelemetry && !telemetry.isDisconnected && !telemetryLowBattery,
                        warning = telemetry.isDisconnected,
                        danger = telemetryLowBattery,
                        onClick = { onOpenModule(SystemModule.WATCH_TELEMETRY) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = SystemModule.WIFI_SYNC.title,
                        summary = wifiSummary,
                        icon = MiuixIcons.Refresh,
                        statusText = wifiStatus,
                        active = (config.wifiConfigSyncEnabled || wifi.isSyncing) && wifi.lastSuccess != false,
                        danger = wifi.lastSuccess == false,
                        onClick = { onOpenModule(SystemModule.WIFI_SYNC) },
                    )
                }
            }
        }

        item(key = "group_app_settings") {
            Column {
                SectionHeader(title = "Apply settings")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = SystemModule.APPEARANCE.title,
                        summary = "Light color, dark color, following system and wallpaper Monet color selection",
                        icon = MiuixIcons.Layers,
                        statusText = state.themeMode.label,
                        active = true,
                        onClick = { onOpenModule(SystemModule.APPEARANCE) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = SystemModule.ABOUT_UPDATE.title,
                        summary = aboutSummary,
                        icon = if (availableUpdate != null) MiuixIcons.Update else MiuixIcons.Info,
                        statusText = aboutStatus,
                        active = availableUpdate != null && !availableUpdate.isPrerelease,
                        warning = availableUpdate?.isPrerelease == true,
                        onClick = { onOpenModule(SystemModule.ABOUT_UPDATE) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemModuleDetailPage(
    module: SystemModule,
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onInspectCompatPackage: (String) -> Unit,
    onOpenScopeSheet: () -> Unit,
) {
    val isRefreshing = when (module) {
        SystemModule.ENVIRONMENT -> state.environment.isChecking
        SystemModule.KEEP_ALIVE -> state.keepAlive.isLoading
        else -> false
    }
    val onRefresh: (() -> Unit)? = when (module) {
        SystemModule.ENVIRONMENT -> {
            { onAction(AppUiAction.RefreshEnvironment) }
        }
        SystemModule.KEEP_ALIVE -> if (state.isRootGranted) {
            { onAction(AppUiAction.RefreshKeepAliveStatus) }
        } else {
            null
        }
        else -> null
    }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
    ) {
        item(key = "system_module_${module.name}") {
            when (module) {
                SystemModule.ENVIRONMENT -> EnvironmentToolsSection(
                    state = state,
                    onAction = onAction,
                    onOpenSetup = onOpenSetup,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                SystemModule.KEEP_ALIVE -> KeepAliveCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.WATCH_TELEMETRY -> WatchTelemetryCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.WIFI_SYNC -> WifiSyncCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.APPEARANCE -> ThemePickerCard(
                    selected = state.themeMode,
                    onSelect = { mode -> onAction(AppUiAction.SetThemeMode(mode)) },
                )

                SystemModule.ABOUT_UPDATE -> AboutUpdateCard(
                    state = state,
                    onAction = onAction,
                    onOpenReleaseNotes = onOpenReleaseNotes,
                    onOpenScopeSheet = onOpenScopeSheet,
                )
            }
        }
    }
}
