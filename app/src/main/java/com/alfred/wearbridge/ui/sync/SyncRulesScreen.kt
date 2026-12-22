package com.alfred.wearbridge.ui.sync

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.compat.HookAvailabilityState
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.InstrumentSwitch
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.ModuleNavigationRow
import com.alfred.wearbridge.ui.components.PageContainer
import com.alfred.wearbridge.ui.components.PillarHeaderCard
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Alarm
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.VolumeOff

/** Secondary module pages under the Device Linkage ("Linkage") tab. */
enum class LinkModule(val title: String) {
    DND_SLEEP("Do not disturb and sleep sync"),
    MODES_AUTO_MUTE("Cinema and wearing a watch to mute sound"),
    ALARM_SYNC("Alarm clock two-way synchronization"),
    CLOCK_CALENDAR("Countdown, World Clock and Calendar"),
}

/**
 * Device Linkage ("Linkage") two-level screen:
 * - Level 1 (`activeModule == null`): compact module directory grouped by domain
 * - Level 2 (`activeModule != null`): focused module detail page
 */
@Composable
fun SyncRulesScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onInspectCompatPackage: (String) -> Unit = {},
    activeModule: LinkModule? = null,
    onOpenModule: (LinkModule) -> Unit = {},
) {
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
        label = "sync_module_nav",
    ) { module ->
        if (module == null) {
            SyncModulesHub(
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onOpenSetup = onOpenSetup,
                onOpenModule = onOpenModule,
            )
        } else {
            SyncModuleDetailPage(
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
private fun SyncModulesHub(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onOpenSetup: () -> Unit,
    onOpenModule: (LinkModule) -> Unit,
) {
    val config = state.config
    val telemetry = state.watchTelemetry

    val dndActive = config.syncEnabled && (config.anyWatchToPhone || config.phoneDndToWatch)
    val dndSummary = when {
        !config.syncEnabled -> "The main switch has been suspended"
        config.anyWatchToPhone && config.phoneDndToWatch -> "Two-way linkage / ${config.dndLevel.label}"
        config.anyWatchToPhone -> "Watch to phone / ${config.dndLevel.label}"
        config.phoneDndToWatch -> "Phone to watch"
        else -> "Synchronization direction is not enabled"
    }
    val dndCompatWarning = hasModuleCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(
            SyncConfig.KEY_SLEEP_TO_DND,
            SyncConfig.KEY_WATCH_DND_TO_DND,
            SyncConfig.KEY_PHONE_DND_TO_WATCH,
        ),
    )

    val modesCount = listOf(config.theaterModeSync, config.wearingAutoMutePhone).count { it }
    val modesSummary = buildList {
        if (config.theaterModeSync) add("Cinema linkage")
        if (config.wearingAutoMutePhone) add("Wear a watch, turn off the screen and mute the sound")
        when (telemetry.isWearing) {
            true -> add("Already worn")
            false -> add("Not wearing")
            null -> Unit
        }
    }.joinToString(" / ").ifEmpty { "Cinema mode synchronization and watch-wearing automatic mute" }
    val modesCompatWarning = hasModuleCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(
            SyncConfig.KEY_THEATER_MODE_SYNC,
            SyncConfig.KEY_WEARING_AUTO_MUTE_PHONE,
        ),
    )

    val alarmActiveCount = listOf(
        config.alarmSync,
        config.alarmSync && config.alarmAlertSync,
        config.alarmSync && config.alarmWatchControl,
    ).count { it }
    val alarmSummary = when {
        !config.alarmSync -> "List synchronization, ring reminder and watch management"
        config.alarmAlertSync && config.alarmWatchControl -> "List synchronization/ring reminder/watch control"
        config.alarmAlertSync -> "List synchronization/ring reminder"
        config.alarmWatchControl -> "List synchronization/watch control"
        else -> "Only synchronize Xiaomi clock alarm list"
    }
    val alarmCompatWarning = hasModuleCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(
            SyncConfig.KEY_ALARM_SYNC,
            SyncConfig.KEY_ALARM_ALERT_SYNC,
            SyncConfig.KEY_ALARM_WATCH_CONTROL,
        ),
    )

    val clockEnabledItems = buildList {
        if (config.timerSyncEnabled) add("Countdown")
        if (config.worldClockSyncEnabled) add("world clock")
        if (config.calendarEnhanceEnabled) add("Calendar enhancements")
    }
    val clockEnabledCount = clockEnabledItems.size
    val clockSummary = if (clockEnabledItems.isNotEmpty()) {
        clockEnabledItems.joinToString(" / ")
    } else {
        "Countdown, world clock and calendar holidays enhancements"
    }
    val clockCompatWarning = hasModuleCompatWarning(
        compat = state.hookCompat,
        switchKeys = listOf(
            SyncConfig.KEY_TIMER_SYNC_ENABLED,
            SyncConfig.KEY_WORLD_CLOCK_SYNC_ENABLED,
            SyncConfig.KEY_CALENDAR_ENHANCE_ENABLED,
        ),
    )

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
    ) {
        if (state.isChecked && !state.isModuleActive) {
            item(key = "inactive_warning") {
                InlineCallout(
                    text = "Module inactive: The following switches are still saved, but will not take effect until LSPosed is enabled and the phone is restarted.",
                    tone = CalloutTone.DANGER,
                    icon = MiuixIcons.Info,
                    actionLabel = "go check",
                    onAction = onOpenSetup,
                )
            }
        }

        item(key = "group_dnd_modes") {
            Column {
                SectionHeader(title = "Do Not Disturb and Mode")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = LinkModule.DND_SLEEP.title,
                        summary = dndSummary,
                        icon = MiuixIcons.VolumeOff,
                        statusText = when {
                            dndCompatWarning -> "Compatibility exception"
                            dndActive -> "Running"
                            else -> "Suspended"
                        },
                        active = dndActive && !dndCompatWarning,
                        warning = dndCompatWarning,
                        onClick = { onOpenModule(LinkModule.DND_SLEEP) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = LinkModule.MODES_AUTO_MUTE.title,
                        summary = modesSummary,
                        icon = MiuixIcons.Link,
                        statusText = if (modesCompatWarning) "Compatibility exception" else "$modesCount/2",
                        active = modesCount > 0 && !modesCompatWarning,
                        warning = modesCompatWarning,
                        onClick = { onOpenModule(LinkModule.MODES_AUTO_MUTE) },
                    )
                }
            }
        }

        item(key = "group_clock_calendar") {
            Column {
                SectionHeader(title = "Clocks and Calendars")
                Spacer(Modifier.height(4.dp))
                SurfaceCard {
                    ModuleNavigationRow(
                        title = LinkModule.ALARM_SYNC.title,
                        summary = alarmSummary,
                        icon = MiuixIcons.Alarm,
                        statusText = when {
                            alarmCompatWarning -> "Compatibility exception"
                            config.alarmSync -> "$alarmActiveCount/3"
                            else -> "Closed"
                        },
                        active = config.alarmSync && !alarmCompatWarning,
                        warning = alarmCompatWarning,
                        onClick = { onOpenModule(LinkModule.ALARM_SYNC) },
                    )
                    CardDivider()
                    ModuleNavigationRow(
                        title = LinkModule.CLOCK_CALENDAR.title,
                        summary = clockSummary,
                        icon = MiuixIcons.GridView,
                        statusText = when {
                            clockCompatWarning -> "Compatibility exception"
                            clockEnabledCount > 0 -> "$clockEnabledCount/3"
                            else -> "Closed"
                        },
                        active = clockEnabledCount > 0 && !clockCompatWarning,
                        warning = clockCompatWarning,
                        onClick = { onOpenModule(LinkModule.CLOCK_CALENDAR) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncModuleDetailPage(
    module: LinkModule,
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onInspectCompatPackage: (String) -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val config = state.config

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
    ) {
        when (module) {
            LinkModule.DND_SLEEP -> {
                item(key = "dnd_header") {
                    DndPillarHeader(config = config, onAction = onAction)
                }
                item(key = "watch_to_phone") {
                    WatchToPhoneCard(
                        config = config,
                        hookCompat = state.hookCompat,
                        onAction = onAction,
                        onInspectCompatPackage = onInspectCompatPackage,
                    )
                }
                item(key = "phone_to_watch") {
                    PhoneToWatchCard(
                        config = config,
                        canRunRoot = state.canRunRoot,
                        rootGranted = state.isRootGranted,
                        hookCompat = state.hookCompat,
                        onAction = onAction,
                        onInspectCompatPackage = onInspectCompatPackage,
                    )
                }
                item(key = "sync_extras") {
                    SyncExtrasCard(config = config, onAction = onAction)
                }
            }

            LinkModule.MODES_AUTO_MUTE -> {
                item(key = "modes_header") {
                    val telemetry = state.watchTelemetry
                    val enabledCount = listOf(config.theaterModeSync, config.wearingAutoMutePhone).count { it }
                    PillarHeaderCard(
                        title = "Mode and wearing linkage",
                        subtitle = "",
                        icon = MiuixIcons.Link,
                        accentColor = if (enabledCount > 0) colors.primary else colors.inkTertiary,
                        accentContainer = if (enabledCount > 0) colors.primaryContainer else colors.well,
                        badgeText = if (enabledCount > 0) "$enabledCount/2 enabled" else "Closed",
                        badgeContentColor = if (enabledCount > 0) colors.primary else colors.inkTertiary,
                        badgeContainerColor = if (enabledCount > 0) colors.primaryContainer else colors.well,
                        badgeDotColor = if (enabledCount > 0) colors.primary else null,
                        borderActive = enabledCount > 0,
                        footer = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MicroBadge(
                                    text = when (telemetry.isWearing) {
                                        true -> "The watch is worn"
                                        false -> "Watch not worn"
                                        null -> "Wearing status unknown"
                                    },
                                    contentColor = if (telemetry.isWearing == true) colors.primary else colors.inkSecondary,
                                    containerColor = if (telemetry.isWearing == true) colors.primaryContainer else colors.well,
                                )
                                MicroBadge(
                                    text = when (telemetry.theaterModeEnabled) {
                                        true -> "Cinema mode on"
                                        false -> "Cinema mode off"
                                        null -> "Theater status unknown"
                                    },
                                    contentColor = if (telemetry.theaterModeEnabled == true) colors.primary else colors.inkSecondary,
                                    containerColor = if (telemetry.theaterModeEnabled == true) colors.primaryContainer else colors.well,
                                )
                            }
                        },
                    )
                }
                item(key = "modes_card") {
                    ModesAutoMuteCard(
                        config = config,
                        telemetry = state.watchTelemetry,
                        hookCompat = state.hookCompat,
                        onAction = onAction,
                        onInspectCompatPackage = onInspectCompatPackage,
                    )
                }
            }

            LinkModule.ALARM_SYNC -> {
                item(key = "alarm_header") {
                    val activeCount = listOf(
                        config.alarmSync,
                        config.alarmSync && config.alarmAlertSync,
                        config.alarmSync && config.alarmWatchControl,
                    ).count { it }
                    PillarHeaderCard(
                        title = "Alarm clock two-way synchronization",
                        subtitle = "",
                        icon = MiuixIcons.Alarm,
                        accentColor = if (config.alarmSync) colors.primary else colors.inkTertiary,
                        accentContainer = if (config.alarmSync) colors.primaryContainer else colors.well,
                        badgeText = if (config.alarmSync) "$activeCount/3 enabled" else "Closed",
                        badgeContentColor = if (config.alarmSync) colors.primary else colors.inkTertiary,
                        badgeContainerColor = if (config.alarmSync) colors.primaryContainer else colors.well,
                        badgeDotColor = if (config.alarmSync) colors.primary else null,
                        borderActive = config.alarmSync,
                        footer = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ActionChip(
                                    text = "Sync alarms now",
                                    icon = MiuixIcons.Refresh,
                                    prominent = config.alarmSync,
                                    enabled = config.alarmSync,
                                    accentColor = colors.primary,
                                    onClick = { onAction(AppUiAction.SyncAlarmsNow) },
                                )
                                if (state.isRootGranted) {
                                    ActionChip(
                                        text = "Restart watch plug-in",
                                        icon = MiuixIcons.Refresh,
                                        enabled = state.canRunRoot,
                                        accentColor = colors.inkSecondary,
                                        onClick = { onAction(AppUiAction.RestartPlugin) },
                                    )
                                }
                            }
                        },
                    )
                }
                item(key = "alarm_card") {
                    AlarmSyncCard(
                        config = config,
                        canRunRoot = state.canRunRoot,
                        rootGranted = state.isRootGranted,
                        hookCompat = state.hookCompat,
                        onAction = onAction,
                        onInspectCompatPackage = onInspectCompatPackage,
                        showScopeCallout = true,
                    )
                }
            }

            LinkModule.CLOCK_CALENDAR -> {
                item(key = "clock_calendar_card") {
                    ClockCalendarCard(
                        config = config,
                        hookCompat = state.hookCompat,
                        onAction = onAction,
                        onInspectCompatPackage = onInspectCompatPackage,
                    )
                }
                item(key = "clock_scope_callout") {
                    InlineCallout(
                        text = "Please check \"Clock\" (${PackageNames.DESKCLOCK}) and the corresponding watch plug-in in the LSPosed scope. After opening it for the first time, restart the clock and plug-in to take effect.",
                        tone = CalloutTone.INFO,
                        icon = MiuixIcons.Info,
                        actionLabel = if (state.isRootGranted) "Restart plugin" else null,
                        actionEnabled = state.canRunRoot,
                        onAction = { onAction(AppUiAction.RestartPlugin) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DndPillarHeader(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val w2pOn = config.syncEnabled && config.anyWatchToPhone
    val p2wOn = config.syncEnabled && config.phoneDndToWatch

    PillarHeaderCard(
        title = "Two-way do not disturb and sleep synchronization",
        subtitle = if (config.syncEnabled) {
            "Watch sleep, manual do not disturb and mobile phone do not disturb are automatically two-way linked according to the rules below."
        } else {
            "Do Not Disturb two-way linkage has been suspended, which does not affect alarm clock synchronization, health bridging and ecological unlocking"
        },
        icon = MiuixIcons.VolumeOff,
        accentColor = if (config.syncEnabled) colors.primary else colors.inkTertiary,
        accentContainer = if (config.syncEnabled) colors.primaryContainer else colors.well,
        borderActive = config.syncEnabled,
        trailing = {
            InstrumentSwitch(
                checked = config.syncEnabled,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(syncEnabled = checked) })
                },
            )
        },
        footer = {
            CardDivider(inset = 0.dp)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MicroBadge(
                    text = if (config.syncEnabled) "Main switch in operation" else "Main switch has been suspended",
                    contentColor = if (config.syncEnabled) colors.primary else colors.inkTertiary,
                    containerColor = if (config.syncEnabled) colors.primaryContainer else colors.well,
                )
                MicroBadge(
                    text = if (w2pOn) "Watch→machine open" else "Table→Machine Close",
                    contentColor = if (w2pOn) colors.primary else colors.inkTertiary,
                    containerColor = if (w2pOn) colors.primaryContainer else colors.well,
                )
                MicroBadge(
                    text = if (p2wOn) "Machine → watch open" else "Machine→Table Close",
                    contentColor = if (p2wOn) colors.primary else colors.inkTertiary,
                    containerColor = if (p2wOn) colors.primaryContainer else colors.well,
                )
                MicroBadge(
                    text = config.dndLevel.label,
                    contentColor = colors.inkSecondary,
                    containerColor = colors.well,
                )
            }
        },
    )
}

private fun hasModuleCompatWarning(
    compat: HookCompatUiState,
    switchKeys: List<String>,
): Boolean = switchKeys.any { key ->
    val st = compat.featureForSwitchKey(key)?.summary?.state
    st == HookAvailabilityState.INCOMPATIBLE_STATIC ||
        st == HookAvailabilityState.RUNTIME_FAILED ||
        st == HookAvailabilityState.DEGRADED
}
