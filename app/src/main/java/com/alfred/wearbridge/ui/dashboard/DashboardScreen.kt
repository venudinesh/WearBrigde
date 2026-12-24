package com.alfred.wearbridge.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.BuildConfig
import com.alfred.wearbridge.core.compat.HookAvailabilityState
import com.alfred.wearbridge.core.config.DndLevel
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.data.update.UpdateDownloadState
import com.alfred.wearbridge.data.update.UpdateDownloader
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CapabilityTile
import com.alfred.wearbridge.ui.components.IconBadge
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.PageContainer
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.WearBridgeIcons
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Alarm
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.icon.extended.Update

/**
  * Primary Dashboard ("Overview") screen:
 * - Optional dismissible app update banner card
 * - Clean Watch Overview Hero Card ([BridgeHeroCard])
 * - Unified 2x2 Capability Grid + System Guardian row (calm single-accent palette, 2-line hierarchy)
 * - Compact 7-day sync chart ([SyncTrendCard]) & recent event list ([EventTimelineCard])
 */
@Composable
fun DashboardScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenDndSync: () -> Unit,
    onOpenAlarmSync: () -> Unit,
    onOpenUnlocks: () -> Unit,
    onOpenHealthBridge: () -> Unit,
    onOpenKeepAlive: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onOpenCompat: () -> Unit = {},
    onOpenWatchTelemetry: () -> Unit = {},
    onOpenToolsPlugin: () -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config
    val health = state.healthBridge
    val ka = state.keepAlive
    val updateInfo = state.update.available?.takeIf { !state.update.dismissedBanner }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        isRefreshing = state.environment.isChecking,
        onRefresh = { onAction(AppUiAction.RefreshEnvironment) },
    ) {
        if (updateInfo != null) {
            item(key = "update_card") {
                val isBetaUpdate = updateInfo.isPrerelease
                val downloadState = state.update.download
                val bannerAccent = when {
                    downloadState is UpdateDownloadState.ReadyToInstall && !downloadState.needsInstallPermission -> {
                        colors.success
                    }
                    downloadState is UpdateDownloadState.Failed -> colors.danger
                    isBetaUpdate -> colors.warning
                    else -> colors.primary
                }
                val bannerAccentContainer = when {
                    downloadState is UpdateDownloadState.ReadyToInstall && !downloadState.needsInstallPermission -> {
                        colors.successContainer
                    }
                    downloadState is UpdateDownloadState.Failed -> colors.dangerContainer
                    isBetaUpdate -> colors.warningContainer
                    else -> colors.primaryContainer
                }
                val updateSubtitle = when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val downloadedText = UpdateDownloader.formatByteSize(downloadState.downloadedBytes)
                        val percent = downloadState.percent
                        when {
                            percent != null && downloadState.totalBytes > 0L -> {
                                "Downloaded $percent% ($downloadedText / ${UpdateDownloader.formatByteSize(downloadState.totalBytes)})"
                            }
                            downloadState.downloadedBytes > 0L -> "Downloaded $downloadedText"
                            else -> "Connecting to download server..."
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        val sizeText = UpdateDownloader.formatByteSize(downloadState.fileSizeBytes)
                        if (downloadState.needsInstallPermission) {
                            "Install package ready ($sizeText); grant install permission"
                        } else {
                            "Install package downloaded ($sizeText); tap to install"
                        }
                    }

                    is UpdateDownloadState.Failed -> "Download failed: ${downloadState.message}"

                    UpdateDownloadState.Idle -> "Current version ${BuildConfig.VERSION_NAME}; in-app updates supported"
                }

                SurfaceCard(
                    cornerRadius = WearBridgeTokens.CardRadius,
                    borderColor = if (downloadState is UpdateDownloadState.Failed) {
                        colors.danger.copy(alpha = if (colors.isDark) 0.36f else 0.25f)
                    } else {
                        Color.Transparent
                    },
                    containerColor = colors.cardTinted,
                    contentPadding = PaddingValues(14.dp),
                    onClick = onOpenReleaseNotes,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(
                            icon = MiuixIcons.Update,
                            contentColor = bannerAccent,
                            containerColor = bannerAccentContainer,
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "New version ${updateInfo.tag}",
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = type.tileTitle,
                                    color = colors.inkPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isBetaUpdate) {
                                    MicroBadge(
                                        text = "beta version",
                                        contentColor = colors.onWarningContainer,
                                        containerColor = colors.warningContainer,
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = updateSubtitle,
                                style = type.cardSummary,
                                color = if (downloadState is UpdateDownloadState.Failed) {
                                    colors.danger
                                } else {
                                    colors.inkSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (downloadState is UpdateDownloadState.Downloading && downloadState.progress != null) {
                        val animatedProgress by animateFloatAsState(
                            targetValue = downloadState.progress ?: 0f,
                            animationSpec = WearBridgeTokens.gentleSpring(),
                            label = "dashboard_update_progress",
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(WearBridgeTokens.PillShape)
                                .background(colors.divider),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(WearBridgeTokens.PillShape)
                                    .background(bannerAccent),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> {
                                ActionChip(
                                    text = "Cancel",
                                    icon = MiuixIcons.Close,
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.CancelUpdateDownload) },
                                )
                                ActionChip(
                                    text = "Details",
                                    prominent = true,
                                    accentColor = bannerAccent,
                                    onClick = onOpenReleaseNotes,
                                )
                            }

                            is UpdateDownloadState.ReadyToInstall -> {
                                ActionChip(
                                    text = "Update instructions",
                                    accentColor = colors.inkSecondary,
                                    onClick = onOpenReleaseNotes,
                                )
                                ActionChip(
                                    text = if (downloadState.needsInstallPermission) "Authorized installation" else "Install now",
                                    prominent = true,
                                    accentColor = bannerAccent,
                                    onClick = { onAction(AppUiAction.InstallDownloadedUpdate) },
                                )
                            }

                            is UpdateDownloadState.Failed -> {
                                ActionChip(
                                    text = "ignore",
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.DismissUpdateBanner) },
                                )
                                ActionChip(
                                    text = "Retry",
                                    prominent = true,
                                    accentColor = bannerAccent,
                                    onClick = { onAction(AppUiAction.DownloadUpdate(forceRedownload = true)) },
                                )
                            }

                            UpdateDownloadState.Idle -> {
                                ActionChip(
                                    text = "ignore",
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.DismissUpdateBanner) },
                                )
                                ActionChip(
                                    text = "Update instructions",
                                    accentColor = colors.inkSecondary,
                                    onClick = onOpenReleaseNotes,
                                )
                                ActionChip(
                                    text = "Download updates",
                                    prominent = true,
                                    accentColor = bannerAccent,
                                    onClick = { onAction(AppUiAction.DownloadUpdate()) },
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "bridge_hero") {
            BridgeHeroCard(
                state = state,
                onOpenSetup = onOpenSetup,
                onOpenWatchTelemetry = onOpenWatchTelemetry,
                onOpenCompat = onOpenCompat,
            )
        }

        item(key = "capability_section") {
            val effective = state.effectiveConfig
            val showHealthBridge = state.showHealthBridge
            val hasAdaptedClock = state.hasAdaptedClock

            val dndActive = (config.syncEnabled && (config.anyWatchToPhone || config.phoneDndToWatch || config.theaterModeSync)) ||
                config.wearingAutoMutePhone
            val dndValue = when {
                !config.syncEnabled && !config.wearingAutoMutePhone -> "Sync is not enabled"
                config.syncEnabled && config.anyWatchToPhone && config.phoneDndToWatch -> "Two-way DND & sleep"
                config.syncEnabled && config.anyWatchToPhone -> "Watch to phone"
                config.syncEnabled && config.phoneDndToWatch -> "Phone to watch"
                config.syncEnabled && config.theaterModeSync -> "Cinema mode linkage"
                config.wearingAutoMutePhone -> "Wear a watch, turn off the screen and mute the sound"
                else -> "Sync direction not set"
            }

            val clockEnabledCount = if (hasAdaptedClock) {
                listOf(
                    effective.alarmSync,
                    effective.timerSyncEnabled,
                    effective.worldClockSyncEnabled,
                    config.calendarEnhanceEnabled,
                ).count { it }
            } else {
                if (config.calendarEnhanceEnabled) 1 else 0
            }
            val clockTileTitle = if (hasAdaptedClock) "Clocks and Calendars" else "Calendar enhancements"
            val clockTileIcon = if (hasAdaptedClock) MiuixIcons.Alarm else WearBridgeIcons.TimerCalendar
            val clockValue = if (hasAdaptedClock) {
                when (clockEnabledCount) {
                    4 -> "Alarms, countdown & calendar"
                    0 -> "Sync is not enabled"
                    else -> "$clockEnabledCount items enabledLinkage"
                }
            } else {
                if (config.calendarEnhanceEnabled) "Holiday display & reminder dismissal" else "Calendar enhancement off"
            }

            val dndCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (config.syncEnabled && config.sleepToDnd) {
                        add(SyncConfig.KEY_SLEEP_TO_DND)
                    }
                    if (config.syncEnabled && config.watchDndToDnd) {
                        add(SyncConfig.KEY_WATCH_DND_TO_DND)
                    }
                    if (config.syncEnabled && config.phoneDndToWatch) {
                        add(SyncConfig.KEY_PHONE_DND_TO_WATCH)
                    }
                    if (config.theaterModeSync) {
                        add(SyncConfig.KEY_THEATER_MODE_SYNC)
                    }
                },
            )
            val clockCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (hasAdaptedClock && effective.alarmSync) {
                        add(SyncConfig.KEY_ALARM_SYNC)
                    }
                    if (hasAdaptedClock && effective.timerSyncEnabled) {
                        add(SyncConfig.KEY_TIMER_SYNC_ENABLED)
                    }
                    if (hasAdaptedClock && effective.worldClockSyncEnabled) {
                        add(SyncConfig.KEY_WORLD_CLOCK_SYNC_ENABLED)
                    }
                    if (config.calendarEnhanceEnabled) {
                        add(SyncConfig.KEY_CALENDAR_ENHANCE_ENABLED)
                    }
                },
            )

            val healthCategoryCount = state.totalHealthCategoryCount
            val healthCompatWarning = showHealthBridge && effective.miHealthSync && hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = listOf(SyncConfig.KEY_MI_HEALTH_SYNC),
            )
            val healthError = showHealthBridge && ((effective.miHealthSync &&
                (health.lastImportOk == false || health.lastAutoSyncOk == false)) || healthCompatWarning)
            val healthStatusText = when {
                healthCompatWarning -> "Abnormal"
                healthError -> "Abnormal"
                effective.miHealthSync -> "${healthCategoryCount} categories"
                else -> "Off"
            }
            val healthValue = when {
                !effective.miHealthSync -> "Bridge off"
                healthError -> "Recent synchronization exception"
                health.totalQueueRecords > 0 -> "${health.totalQueueRecords} records pending write"
                effective.healthAutoSync -> "Automatic silent synchronization in the background"
                else -> "Manual sync mode"
            }

            val unlockCount = state.enabledUnlockCount
            val totalUnlocks = state.totalUnlockCount
            val companionToolsCount = listOf(
                config.voiceRecorderEnhanceEnabled,
                config.cameraControllerEnabled,
            ).count { it }
            val ecoTotalCount = totalUnlocks + 2
            val ecoEnabledCount = unlockCount + companionToolsCount
            val unlockValue = when {
                ecoEnabledCount == 0 -> "No extensions enabled"
                unlockCount > 0 && companionToolsCount > 0 -> "$unlockCount unlocks, $companionToolsCount tools"
                unlockCount > 0 -> "$unlockCount feature unlocks on"
                else -> "$companionToolsCount watch tools on"
            }
            val unlockOnlyCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (config.shmRegionUnlock) add(SyncConfig.KEY_SHM_REGION_UNLOCK)
                    if (config.unlockShmAgeGate) add(SyncConfig.KEY_UNLOCK_SHM_AGE_GATE)
                    if (config.shealthRegionUnlock) add(SyncConfig.KEY_SHEALTH_REGION_UNLOCK)
                    if (config.unlockSHealthAdvanced) add(SyncConfig.KEY_UNLOCK_SHEALTH_ADVANCED)
                    if (config.watchVendorSpoof) add(SyncConfig.KEY_WATCH_VENDOR_SPOOF)
                    if (config.wearableDeviceUnlock) add(SyncConfig.KEY_WEARABLE_DEVICE_UNLOCK)
                    if (config.wearableRegionUnlock) add(SyncConfig.KEY_WEARABLE_REGION_UNLOCK)
                    if (config.spayUpdateCheckDisabled) add(SyncConfig.KEY_SPAY_UPDATE_CHECK_DISABLED)
                    if (config.spaySkipAccountCheck) add(SyncConfig.KEY_SPAY_SKIP_ACCOUNT_CHECK)
                },
            )
            val toolsOnlyCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (config.voiceRecorderEnhanceEnabled) add(SyncConfig.KEY_VOICE_RECORDER_ENHANCE_ENABLED)
                    if (config.cameraControllerEnabled) add(SyncConfig.KEY_CAMERA_CONTROLLER_ENABLED)
                },
            )
            val ecoCompatWarning = unlockOnlyCompatWarning || toolsOnlyCompatWarning

            val kaActive = state.isRootGranted && ka.config.enabled
            val kaHasWarning = !state.isRootGranted || ka.frozenCount > 0
            val kaStatusText = when {
                !state.isRootGranted -> "Root required"
                ka.frozenCount > 0 -> "${ka.frozenCount} frozen"
                kaActive && ka.totalCount > 0 -> "${ka.runningCount}/${ka.totalCount} running"
                kaActive -> "Guarding"
                else -> "Not turned on"
            }
            val kaSubtitle = when {
                !state.isRootGranted -> "Grant Root for background keep-alive and Wi-Fi password sync"
                ka.frozenCount > 0 -> "Managed app freeze detected; tap to unfreeze and harden"
                kaActive && config.wifiConfigSyncEnabled -> "Process keep-alive guard and Wi-Fi password sync running"
                kaActive -> "Doze whitelist and OOM keep-alive guard active"
                else -> "Manage background keep-alive, battery notification and Wi-Fi sync"
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Core features")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CapabilityTile(
                        title = "Do Not Disturb and Mode",
                        value = dndValue,
                        detail = "",
                        icon = WearBridgeIcons.MoonSleep,
                        accentColor = colors.primary,
                        accentContainer = colors.primaryContainer,
                        statusText = when {
                            dndCompatWarning -> "Abnormal"
                            dndActive -> "On"
                            else -> "Off"
                        },
                        statusActive = dndActive && !dndCompatWarning,
                        statusWarning = dndCompatWarning,
                        onClick = onOpenDndSync,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    CapabilityTile(
                        title = clockTileTitle,
                        value = clockValue,
                        detail = "",
                        icon = clockTileIcon,
                        accentColor = colors.primary,
                        accentContainer = colors.primaryContainer,
                        statusText = when {
                            clockCompatWarning -> "Abnormal"
                            hasAdaptedClock -> "$clockEnabledCount/4"
                            config.calendarEnhanceEnabled -> "On"
                            else -> "Off"
                        },
                        statusActive = clockEnabledCount > 0 && !clockCompatWarning,
                        statusWarning = clockCompatWarning,
                        onClick = onOpenAlarmSync,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showHealthBridge) {
                        CapabilityTile(
                            title = "health bridge",
                            value = healthValue,
                            detail = "",
                            icon = WearBridgeIcons.HeartPulse,
                            accentColor = colors.primary,
                            accentContainer = colors.primaryContainer,
                            statusText = healthStatusText,
                            statusActive = effective.miHealthSync && !healthError,
                            statusWarning = healthError,
                            onClick = onOpenHealthBridge,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        CapabilityTile(
                            title = "Ecology and Tools",
                            value = unlockValue,
                            detail = "",
                            icon = MiuixIcons.Unlock,
                            accentColor = colors.primary,
                            accentContainer = colors.primaryContainer,
                            statusText = if (ecoCompatWarning) "Abnormal" else "$ecoEnabledCount/$ecoTotalCount",
                            statusActive = ecoEnabledCount > 0 && !ecoCompatWarning,
                            statusWarning = ecoCompatWarning,
                            onClick = {
                                if (unlockCount == 0 && companionToolsCount > 0) {
                                    onOpenToolsPlugin()
                                } else {
                                    onOpenUnlocks()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    } else {
                        // Balanced 2x2 grid when Health Bridge is hidden on non-Xiaomi devices
                        CapabilityTile(
                            title = "Ecosystem Unlock",
                            value = if (unlockCount > 0) "$unlockCount feature unlocks on" else "No unlocks enabled",
                            detail = "",
                            icon = MiuixIcons.Unlock,
                            accentColor = colors.primary,
                            accentContainer = colors.primaryContainer,
                            statusText = if (unlockOnlyCompatWarning) "Abnormal" else "$unlockCount/$totalUnlocks",
                            statusActive = unlockCount > 0 && !unlockOnlyCompatWarning,
                            statusWarning = unlockOnlyCompatWarning,
                            onClick = onOpenUnlocks,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        val toolsValue = when {
                            state.watchPlugin.connected -> "Watch plug-in connected"
                            companionToolsCount > 0 -> "$companionToolsCount watch tools on"
                            else -> "Remote camera, recorder & watch plug-in"
                        }
                        val toolsActive = state.watchPlugin.connected || companionToolsCount > 0
                        CapabilityTile(
                            title = "Tools & plug-ins",
                            value = toolsValue,
                            detail = "",
                            icon = WearBridgeIcons.WatchTerminal,
                            accentColor = colors.primary,
                            accentContainer = colors.primaryContainer,
                            statusText = when {
                                toolsOnlyCompatWarning -> "Abnormal"
                                state.watchPlugin.connected -> "Connected"
                                companionToolsCount > 0 -> "$companionToolsCount/2"
                                else -> "ready"
                            },
                            statusActive = toolsActive && !toolsOnlyCompatWarning,
                            statusWarning = toolsOnlyCompatWarning,
                            onClick = onOpenToolsPlugin,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }

                SurfaceCard(
                    cornerRadius = WearBridgeTokens.TileRadius,
                    borderColor = if (ka.frozenCount > 0) {
                        colors.warning.copy(alpha = if (colors.isDark) 0.36f else 0.28f)
                    } else {
                        Color.Transparent
                    },
                    contentPadding = PaddingValues(15.dp),
                    onClick = onOpenKeepAlive,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(
                            icon = WearBridgeIcons.ProcessGuard,
                            contentColor = when {
                                kaHasWarning -> colors.warning
                                kaActive -> colors.primary
                                else -> colors.inkTertiary
                            },
                            containerColor = when {
                                kaHasWarning -> colors.warningContainer
                                kaActive -> colors.primaryContainer
                                else -> colors.well
                            },
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Process keep-alive & system guard",
                                style = type.tileTitle,
                                color = colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = kaSubtitle,
                                style = type.cardSummary,
                                color = if (ka.frozenCount > 0) colors.warning else colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = kaStatusText,
                            style = type.caption,
                            color = if (kaHasWarning) colors.warning else colors.inkTertiary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Icon(
                            imageVector = MiuixIcons.ChevronForward,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = colors.inkTertiary,
                        )
                    }
                }
            }
        }

        item(key = "telemetry_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Linkage log")
                SyncTrendCard(days = state.weeklyTrend)
                EventTimelineCard(
                    events = state.events,
                    reportEventsEnabled = state.config.reportEvents,
                    onEnableEventReporting = {
                        onAction(AppUiAction.UpdateConfig { it.copy(reportEvents = true) })
                    },
                    onClearEvents = {
                        onAction(AppUiAction.ClearEventLogs)
                        onAction(AppUiAction.ClearSyncStats)
                    },
                )
            }
        }
    }
}

private fun hasPillarCompatWarning(
    compat: HookCompatUiState,
    enabledSwitchKeys: List<String>,
): Boolean {
    return enabledSwitchKeys.any { key ->
        val st = compat.featureForSwitchKey(key)?.summary?.state
        st == HookAvailabilityState.INCOMPATIBLE_STATIC ||
            st == HookAvailabilityState.RUNTIME_FAILED ||
            st == HookAvailabilityState.DEGRADED
    }
}
