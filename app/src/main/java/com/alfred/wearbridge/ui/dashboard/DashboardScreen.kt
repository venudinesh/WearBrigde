package com.alfred.wearbridge.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Alarm
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.icon.extended.VolumeOff

/**
 * Primary Dashboard ("Overview") screen:
 * - Dismissible app update card (when a new release is available)
 * - Signature Horological Watch <-> Phone Bridge Cockpit
 * - 5-Pillar Architectural Capability Matrix with 1-tap deep links
 * - 7-day bidirectional trend chart & filterable activity timeline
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
                    downloadState is UpdateDownloadState.ReadyToInstall && !downloadState.needsInstallPermission ->
                        colors.primary
                    downloadState is UpdateDownloadState.Failed -> colors.danger
                    isBetaUpdate -> colors.warning
                    else -> colors.primary
                }
                val bannerAccentContainer = when {
                    downloadState is UpdateDownloadState.ReadyToInstall && !downloadState.needsInstallPermission ->
                        colors.primaryContainer
                    downloadState is UpdateDownloadState.Failed -> colors.dangerContainer
                    isBetaUpdate -> colors.warningContainer
                    else -> colors.primaryContainer
                }
                val updateSubtitle = when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val downloadedText = UpdateDownloader.formatByteSize(downloadState.downloadedBytes)
                        val percent = downloadState.percent
                        when {
                            percent != null && downloadState.totalBytes > 0L ->
                                "Downloading $percent% within the app, $downloadedText / ${UpdateDownloader.formatByteSize(downloadState.totalBytes)} already downloaded"
                            downloadState.downloadedBytes > 0L ->
                                "Downloading within the app, $downloadedText has been downloaded"
                            else -> "Connecting to download server..."
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        val sizeText = UpdateDownloader.formatByteSize(downloadState.fileSizeBytes)
                        if (downloadState.needsInstallPermission) {
                            "The installation package is ready ($sizeText). You can install it after authorizing the installation of unknown applications."
                        } else {
                            "The installation package has been downloaded ($sizeText), click to install directly"
                        }
                    }

                    is UpdateDownloadState.Failed -> "In-app download failed: ${downloadState.message}"

                    UpdateDownloadState.Idle ->
                        "Current version ${BuildConfig.VERSION_NAME}, supports direct download of updates within the app"
                }

                SurfaceCard(
                    cornerRadius = WearBridgeTokens.CardRadius,
                    borderColor = bannerAccent.copy(alpha = 0.35f),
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
                                    text = "New version ${updateInfo.tag} found",
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = type.tileTitle,
                                    color = colors.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isBetaUpdate) {
                                    MicroBadge(
                                        text = "beta version",
                                        contentColor = colors.warning,
                                        containerColor = colors.warningContainer,
                                    )
                                }
                            }
                            Text(
                                text = updateSubtitle,
                                style = type.caption,
                                color = if (downloadState is UpdateDownloadState.Failed) colors.danger else colors.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (downloadState is UpdateDownloadState.Downloading && downloadState.progress != null) {
                        val animatedProgress by animateFloatAsState(
                            targetValue = downloadState.progress ?: 0f,
                            label = "dashboard_update_progress",
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(WearBridgeTokens.MicroBadgeShape)
                                .background(colors.divider),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(WearBridgeTokens.MicroBadgeShape)
                                    .background(bannerAccent),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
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
                                    text = "View details",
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
                                    icon = MiuixIcons.Close,
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.DismissUpdateBanner) },
                                )
                                ActionChip(
                                    text = "Retry download",
                                    prominent = true,
                                    accentColor = bannerAccent,
                                    onClick = { onAction(AppUiAction.DownloadUpdate(forceRedownload = true)) },
                                )
                            }

                            UpdateDownloadState.Idle -> {
                                ActionChip(
                                    text = "ignore",
                                    icon = MiuixIcons.Close,
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.DismissUpdateBanner) },
                                )
                                ActionChip(
                                    text = "Update instructions",
                                    accentColor = bannerAccent,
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
                onOpenCompat = onOpenCompat,
            )
        }

        item(key = "capability_header") {
            SectionHeader(
                title = "Capability module",
                subtitle = "Click to enter the corresponding configuration page",
            )
        }

        // Row 1: Sleep/DND/Modes Sync + Clock/Calendar Sync
        item(key = "capability_row_1") {
            val dndActive = (config.syncEnabled && (config.anyWatchToPhone || config.phoneDndToWatch || config.theaterModeSync)) ||
                config.wearingAutoMutePhone
            val dndValue = when {
                !config.syncEnabled && !config.wearingAutoMutePhone -> "The main switch has been suspended"
                config.syncEnabled && config.anyWatchToPhone && config.phoneDndToWatch -> "Two-way linkage"
                config.syncEnabled && config.anyWatchToPhone -> "watch to phone"
                config.syncEnabled && config.phoneDndToWatch -> "Phone to watch"
                config.syncEnabled && config.theaterModeSync -> "Cinema linkage in progress"
                config.wearingAutoMutePhone -> "The watch is muted"
                else -> "Direction is not enabled"
            }
            val modeTags = buildList {
                if (config.syncEnabled) add(shortDndLevelLabel(config.dndLevel))
                if (config.theaterModeSync) add("cinema")
                if (config.wearingAutoMutePhone) add("Wearing a silent watch")
            }
            val dndDetail = if (modeTags.isNotEmpty()) {
                modeTags.joinToString(" / ")
            } else {
                "Do Not Disturb / Cinema / Wear a watch to mute"
            }

            val clockEnabledCount = listOf(
                config.alarmSync,
                config.timerSyncEnabled,
                config.worldClockSyncEnabled,
                config.calendarEnhanceEnabled,
            ).count { it }
            val clockValue = when (clockEnabledCount) {
                4 -> "Complete set of clock calendar"
                0 -> "Sync is not enabled"
                else -> "$clockEnabledCount items enabled"
            }

            val dndCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (config.syncEnabled && config.sleepToDnd) add(SyncConfig.KEY_SLEEP_TO_DND)
                    if (config.syncEnabled && config.watchDndToDnd) add(SyncConfig.KEY_WATCH_DND_TO_DND)
                    if (config.syncEnabled && config.phoneDndToWatch) add(SyncConfig.KEY_PHONE_DND_TO_WATCH)
                    if (config.theaterModeSync) add(SyncConfig.KEY_THEATER_MODE_SYNC)
                },
            )
            val clockCompatWarning = hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = buildList {
                    if (config.alarmSync) add(SyncConfig.KEY_ALARM_SYNC)
                    if (config.timerSyncEnabled) add(SyncConfig.KEY_TIMER_SYNC_ENABLED)
                    if (config.worldClockSyncEnabled) add(SyncConfig.KEY_WORLD_CLOCK_SYNC_ENABLED)
                    if (config.calendarEnhanceEnabled) add(SyncConfig.KEY_CALENDAR_ENHANCE_ENABLED)
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CapabilityTile(
                    title = "Do Not Disturb and Mode",
                    value = dndValue,
                    detail = dndDetail,
                    icon = MiuixIcons.VolumeOff,
                    accentColor = colors.primary,
                    accentContainer = colors.primaryContainer,
                    statusText = if (dndCompatWarning) "Compatibility exception" else if (dndActive) "Running" else "Suspended",
                    statusActive = dndActive && !dndCompatWarning,
                    statusWarning = dndCompatWarning,
                    onClick = onOpenDndSync,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                CapabilityTile(
                    title = "Clocks and Calendars",
                    value = clockValue,
                    detail = "Alarm clock/countdown/calendar",
                    icon = MiuixIcons.Alarm,
                    accentColor = colors.primary,
                    accentContainer = colors.primaryContainer,
                    statusText = if (clockCompatWarning) "Compatibility exception" else "$clockEnabledCount/4",
                    statusActive = clockEnabledCount > 0 && !clockCompatWarning,
                    statusWarning = clockCompatWarning,
                    onClick = onOpenAlarmSync,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        // Row 2: 21-Type Health Bridge + Ecosystem Unlocks & Companion Tools
        item(key = "capability_row_2") {
            val healthCategoryCount = state.totalHealthCategoryCount
            val healthCompatWarning = config.miHealthSync && hasPillarCompatWarning(
                compat = state.hookCompat,
                enabledSwitchKeys = listOf(SyncConfig.KEY_MI_HEALTH_SYNC),
            )
            val healthError = (config.miHealthSync &&
                (health.lastImportOk == false || health.lastAutoSyncOk == false)) || healthCompatWarning
            val healthStatusText = when {
                healthCompatWarning -> "Compatibility exception"
                healthError -> "Abnormal"
                config.miHealthSync && config.healthAutoSync -> "automatic silence"
                config.miHealthSync -> "manual only"
                else -> "Not turned on"
            }
            val healthValue = when {
                !config.miHealthSync -> "Bridge is closed"
                healthError -> "Recent synchronization exception"
                health.totalQueueRecords > 0 -> "${health.totalQueueRecords} items to be synchronized"
                else -> "$healthCategoryCount Health-like full bridge"
            }
            val healthDetail = when {
                !config.miHealthSync -> "Support $healthCategoryCount like Samsung to Xiaomi Health"
                config.healthAutoSync -> formatHealthIntervalShort(config.healthSyncIntervalMin)
                else -> "Manually trigger background writes"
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
                unlockCount == totalUnlocks && companionToolsCount > 0 -> "Fully Unlocked + $companionToolsCount Tools"
                unlockCount > 0 && companionToolsCount > 0 -> "Unlock $unlockCount / Tool $companionToolsCount"
                unlockCount > 0 -> "$unlockCount/$totalUnlocks items unlocked"
                companionToolsCount > 0 -> "$companionToolsCount tools opened"
                else -> "Ecological extension is not enabled"
            }

            val ecoCompatWarning = hasPillarCompatWarning(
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
                    if (config.voiceRecorderEnhanceEnabled) add(SyncConfig.KEY_VOICE_RECORDER_ENHANCE_ENABLED)
                    if (config.cameraControllerEnabled) add(SyncConfig.KEY_CAMERA_CONTROLLER_ENABLED)
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CapabilityTile(
                    title = "health bridge",
                    value = healthValue,
                    detail = healthDetail,
                    icon = MiuixIcons.Favorites,
                    accentColor = colors.primary,
                    accentContainer = colors.primaryContainer,
                    statusText = healthStatusText,
                    statusActive = config.miHealthSync && !healthError,
                    statusWarning = healthError,
                    onClick = onOpenHealthBridge,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                CapabilityTile(
                    title = "Ecology and Tools",
                    value = unlockValue,
                    detail = "Unlock/Camera/Recording/Plugins",
                    icon = MiuixIcons.Unlock,
                    accentColor = colors.primary,
                    accentContainer = colors.primaryContainer,
                    statusText = if (ecoCompatWarning) "Compatibility exception" else "$ecoEnabledCount/$ecoTotalCount",
                    statusActive = ecoEnabledCount > 0 && !ecoCompatWarning,
                    statusWarning = ecoCompatWarning,
                    onClick = onOpenUnlocks,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        // Row 3: Full-width Root Process Keep-Alive & Wi-Fi Sync Bar
        item(key = "capability_row_keepalive") {
            val kaActive = state.isRootGranted && ka.config.enabled
            val wifiSuffix = if (config.wifiConfigSyncEnabled) {
                if (state.wifiSync.lastSyncedCount > 0) {
                    " /Wi-Fi synced ${state.wifiSync.lastSyncedCount} group"
                } else {
                    " / Wi-Fi sync is on"
                }
            } else {
                ""
            }
            val (kaStatusText, kaStatusColor) = when {
                !state.isRootGranted -> "Root required" to colors.warning
                ka.frozenCount > 0 -> "There is a freeze" to colors.warning
                kaActive && ka.totalCount > 0 -> "Guard ${ka.runningCount}/${ka.totalCount}" to colors.primary
                kaActive -> "Guarding" to colors.primary
                else -> "Not turned on" to colors.inkTertiary
            }
            val kaSubtitle = when {
                !state.isRootGranted -> "After granting Root, process keep-alive, Wi-Fi password synchronization and anti-freeze reinforcement can be enabled."
                ka.frozenCount > 0 -> "${ka.frozenCount} targets are detected as frozen, click to unfreeze and reinforce immediately"
                kaActive && ka.totalCount > 0 -> "Core survival ${ka.coreRunningCount}/${ka.coreTargets.size} / OOM hardening ${ka.oomProtectedCount} items $wifiSuffix"
                kaActive -> "Doze whitelist / active group / OOM -700$wifiSuffix"
                else -> "Process keep-alive, watch battery focus notification and Root Wi-Fi password synchronization"
            }

            SurfaceCard(
                cornerRadius = WearBridgeTokens.CardRadius,
                borderColor = if (ka.frozenCount > 0) colors.warning.copy(alpha = 0.42f) else colors.cardBorder,
                contentPadding = PaddingValues(14.dp),
                onClick = onOpenKeepAlive,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Background,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = kaStatusColor,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Keep alive and Wi-Fi sync",
                            style = type.tileTitle,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = kaSubtitle,
                            style = type.caption,
                            color = if (ka.frozenCount > 0) colors.warning else colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(kaStatusColor, CircleShape),
                        )
                        Text(
                            text = kaStatusText,
                            style = type.microBadge.copy(fontWeight = FontWeight.SemiBold),
                            color = kaStatusColor,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = colors.inkTertiary,
                    )
                }
            }
        }

        item(key = "telemetry_header") {
            SectionHeader(title = "Linked trends and events")
        }

        item(key = "trend_card") {
            SyncTrendCard(days = state.weeklyTrend)
        }

        item(key = "timeline_card") {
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

private fun shortDndLevelLabel(level: DndLevel): String = when (level) {
    DndLevel.PRIORITY -> "Priority"
    DndLevel.ALARMS -> "Alarms only"
    DndLevel.NONE -> "Total silence"
}

private fun formatHealthIntervalShort(minutes: Int): String = when {
    minutes <= 0 -> "Event automatically triggered"
    minutes < 60 -> "Every $minutes minutes"
    minutes % 60 == 0 -> "Digging every ${minutes / 60} hours"
    else -> "Every $minutes minutes"
}

private fun hasPillarCompatWarning(
    compat: HookCompatUiState,
    enabledSwitchKeys: List<String>,
): Boolean = enabledSwitchKeys.any { key ->
    val st = compat.featureForSwitchKey(key)?.summary?.state
    st == HookAvailabilityState.INCOMPATIBLE_STATIC ||
        st == HookAvailabilityState.RUNTIME_FAILED ||
        st == HookAvailabilityState.DEGRADED
}
