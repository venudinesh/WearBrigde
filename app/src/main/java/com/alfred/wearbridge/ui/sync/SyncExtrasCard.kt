package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.components.BridgeSwitchRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

/** Event telemetry preferences and quick fallback-path sleep simulation strip. */
@Composable
fun SyncExtrasCard(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    Column(modifier = modifier) {
        SectionHeader(title = "Linkage records and prompts")
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            BridgeSwitchRow(
                title = "Record linkage events",
                summary = "Track each status linkage in the log and trend graph on the overview page",
                checked = config.reportEvents,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(reportEvents = checked) })
                },
            )
            CardDivider()
            BridgeSwitchRow(
                title = "Prompt pops up when switching to Do Not Disturb",
                summary = "Toast pops up on the phone screen when automatically switching to Do Not Disturb in the background",
                checked = config.syncToast,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(syncToast = checked) })
                },
            )
        }

        Spacer(Modifier.height(14.dp))

        SectionHeader(
            title = "Quick joint debugging test",
            subtitle = "Use this app's backup link to verify the Do Not Disturb switch, which will not affect the status of your watch.",
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "Simulate going to sleep",
                    onClick = { onAction(AppUiAction.SimulateWatchSleep(true)) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "Simulate exiting sleep",
                    onClick = { onAction(AppUiAction.SimulateWatchSleep(false)) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (!config.syncEnabled) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "The Do Not Disturb linkage master switch is currently suspended, and simulated sleep events will be ignored.",
                    style = type.caption,
                    color = colors.warning,
                )
            }
        }
    }
}
