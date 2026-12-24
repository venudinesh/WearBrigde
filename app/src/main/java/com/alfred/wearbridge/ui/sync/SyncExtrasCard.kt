package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.components.BridgeSwitchRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.CollapsibleSectionCard
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info

/**
 * Event telemetry preferences and collapsible sleep simulation test tools.
 */
@Composable
fun SyncExtrasCard(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SectionHeader(title = "Recording and notifications")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            BridgeSwitchRow(
                title = "Record linkage events",
                summary = null,
                checked = config.reportEvents,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(reportEvents = checked) })
                },
            )
            CardDivider()
            BridgeSwitchRow(
                title = "Prompt pops up when switching to Do Not Disturb",
                summary = null,
                checked = config.syncToast,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(syncToast = checked) })
                },
            )
        }

        Spacer(Modifier.height(WearBridgeTokens.CardGap))

        CollapsibleSectionCard(
            title = "Sleep simulation testing",
            subtitle = null,
            icon = null,
            initiallyExpanded = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SyncActionButton(
                        text = "Simulate going to sleep",
                        primary = true,
                        enabled = true,
                        onClick = { onAction(AppUiAction.SimulateWatchSleep(true)) },
                        modifier = Modifier.weight(1f),
                    )
                    SyncActionButton(
                        text = "Simulate exiting sleep",
                        primary = false,
                        enabled = true,
                        onClick = { onAction(AppUiAction.SimulateWatchSleep(false)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!config.syncEnabled) {
                    InlineCallout(
                        text = "Master switch is paused; simulated sleep events will be ignored.",
                        tone = CalloutTone.WARNING,
                        icon = MiuixIcons.Info,
                    )
                }
            }
        }
    }
}
