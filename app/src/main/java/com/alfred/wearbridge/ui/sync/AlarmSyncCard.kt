package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info

/**
 * Alarm Sync card: bridges Xiaomi DeskClock (`com.android.deskclock`) with Samsung Galaxy Watch's
 * native Alarm app (alarm list sync, ringing alerts, watch dismiss/snooze, and watch edits).
 */
@Composable
fun AlarmSyncCard(
    config: SyncConfig,
    canRunRoot: Boolean,
    rootGranted: Boolean,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
    showScopeCallout: Boolean = true,
) {
    val colors = WearBridgeTheme.colors
    val activeCount = listOf(
        config.alarmSync,
        config.alarmSync && config.alarmAlertSync,
        config.alarmSync && config.alarmWatchControl,
    ).count { it }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Alarm clock two-way synchronization",
            subtitle = PackageNames.DESKCLOCK,
            badgeText = "$activeCount/3",
            badgeContentColor = if (config.alarmSync) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (config.alarmSync) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Synchronize mobile alarm clock to watch",
                summary = "Synchronize the alarm list of Xiaomi Clock to the watch \"Alarm Clock\" application in real time",
                checked = config.alarmSync,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_ALARM_SYNC,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(alarmSync = checked) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Synchronous ring reminder and control",
                summary = "When the mobile phone alarm rings, the watch vibrates simultaneously to remind you, and supports turning off or snoozing on the watch side.",
                checked = config.alarmAlertSync,
                enabled = config.alarmSync,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_ALARM_ALERT_SYNC,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(alarmAlertSync = checked) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Allow the watch to manage phone alarms",
                summary = "Synchronously write back the phone clock when turning on or off the watch, modifying the time, or deleting the phone alarm clock.",
                checked = config.alarmWatchControl,
                enabled = config.alarmSync,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_ALARM_WATCH_CONTROL,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(alarmWatchControl = checked) })
                },
            )
            CardDivider()
            BridgeActionRow(
                title = "Immediately sync all alarm clocks to your watch",
                summary = if (config.alarmSync) {
                    "Read Xiaomi clock alarm immediately and push to watch"
                } else {
                    "Available after alarm clock synchronization is turned on"
                },
                enabled = config.alarmSync,
                onClick = { onAction(AppUiAction.SyncAlarmsNow) },
            )
        }
        if (showScopeCallout) {
            Spacer(Modifier.height(10.dp))
            InlineCallout(
                text = "Please check \"Clock\" (${PackageNames.DESKCLOCK}) and the watch plug-in in the LSPosed scope. After opening it for the first time, restart the clock and plug-in to take effect.",
                tone = CalloutTone.INFO,
                icon = MiuixIcons.Info,
                actionLabel = if (rootGranted) "Restart plugin" else null,
                actionEnabled = canRunRoot,
                onAction = { onAction(AppUiAction.RestartPlugin) },
            )
        }
    }
}
