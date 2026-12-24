package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info

/**
 * Alarm Sync card: bridges Xiaomi DeskClock with Galaxy Watch's native Alarm app.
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
    showScopeCallout: Boolean = false,
) {
    Column(modifier = modifier) {
        SectionHeader(title = "Xiaomi Clock alarm sync")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Synchronize mobile alarm clock to watch",
                summary = "Automatically syncs Xiaomi Clock alarm list to the watch's native alarm clock",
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
                summary = "Pushes watch reminders when an alarm rings, with dismiss or snooze from the watch",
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
                summary = "Supports turning phone alarms on or off, changing their time, or deleting them from the watch",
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SyncActionButton(
                    text = "Sync all alarms now",
                    primary = true,
                    enabled = config.alarmSync,
                    onClick = { onAction(AppUiAction.SyncAlarmsNow) },
                    modifier = Modifier.weight(1.35f),
                )
                if (rootGranted) {
                    SyncActionButton(
                        text = "Restart plugin",
                        primary = false,
                        enabled = canRunRoot,
                        onClick = { onAction(AppUiAction.RestartPlugin) },
                        modifier = Modifier.weight(0.85f),
                    )
                }
            }
        }
        if (showScopeCallout) {
            Spacer(Modifier.height(10.dp))
            InlineCallout(
                text = "Select Xiaomi Clock (${PackageNames.DESKCLOCK}) and the watch plug-in in LSPosed scope.",
                tone = CalloutTone.INFO,
                icon = MiuixIcons.Info,
            )
        }
    }
}

/** Full-width single-line tactile button that never wraps labels on 360dp screens. */
@Composable
internal fun SyncActionButton(
    text: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val bgColor = if (primary) colors.primarySolid else colors.well
    val contentColor = if (primary) colors.onPrimary else colors.inkPrimary

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .clip(WearBridgeTokens.ChipShape)
            .background(bgColor)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = type.label.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
