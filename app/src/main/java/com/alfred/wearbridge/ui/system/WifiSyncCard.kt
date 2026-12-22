package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.BridgeSwitchRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val wifiSyncTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * Root-backed Wi-Fi password sync card rendered in System Segment 0 ("System Environment").
 * Reads saved personal networks from `WifiConfigStore.xml` via Root without persisting credentials.
 */
@Composable
fun WifiSyncCard(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config
    val wifi = state.wifiSync
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot

    val badgeText = when {
        wifi.isSyncing -> "Synchronizing"
        wifi.lastSuccess == true && wifi.lastSyncedCount > 0 -> "${wifi.lastSyncedCount} synced"
        wifi.lastSuccess == true -> "Synced"
        wifi.lastSuccess == false -> "Sync failed"
        else -> null
    }
    val badgeFg = when {
        wifi.isSyncing -> colors.primary
        wifi.lastSuccess == true -> colors.primary
        wifi.lastSuccess == false -> colors.danger
        else -> colors.inkTertiary
    }
    val badgeBg = when {
        wifi.isSyncing -> colors.primaryContainer
        wifi.lastSuccess == true -> colors.primaryContainer
        wifi.lastSuccess == false -> colors.dangerContainer
        else -> colors.well
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Root Wi-Fi password synchronization with one click",
            subtitle = "Read the saved personal Wi-Fi configuration of this device and push it to Galaxy Watch",
            badgeText = badgeText,
            badgeContentColor = badgeFg,
            badgeContainerColor = badgeBg,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            BridgeSwitchRow(
                title = "Enable Wi-Fi password synchronization",
                summary = "Automatically skip the corporate network and temporary hotspots, and the plain text of passwords will not be written to disk or logs.",
                checked = config.wifiConfigSyncEnabled,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleWifiConfigSync(enabled))
                },
            )
            CardDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!rootOk) {
                    InlineCallout(
                        text = "Reading the system WifiConfigStore.xml requires Root permission. Please grant Root in the permission wizard before performing synchronization.",
                        tone = CalloutTone.WARNING,
                        icon = MiuixIcons.Info,
                    )
                } else {
                    val resultText = wifi.lastResultText?.takeIf { it.isNotBlank() }
                    if (resultText != null) {
                        val statusTint = when (wifi.lastSuccess) {
                            true -> colors.primary
                            false -> colors.danger
                            null -> colors.inkSecondary
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(statusTint, CircleShape),
                            )
                            if (wifi.lastSyncedAt > 0L) {
                                Text(
                                    text = formatWifiSyncTime(wifi.lastSyncedAt),
                                    style = type.monoMeta,
                                    color = statusTint,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = resultText,
                                modifier = Modifier.weight(1f),
                                style = type.caption,
                                color = statusTint,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = if (config.wifiConfigSyncEnabled) {
                                "Not synced yet; click the button below to instantly push your phone's saved personal Wi-Fi to your watch."
                            } else {
                                "Please turn on the upper switch first to allow pushing Wi-Fi configuration to the watch."
                            },
                            style = type.caption,
                            color = colors.inkTertiary,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionChip(
                        text = if (wifi.isSyncing) "Syncing..." else "Instantly sync Wi-Fi to your watch",
                        icon = MiuixIcons.Refresh,
                        prominent = rootOk && config.wifiConfigSyncEnabled,
                        enabled = canRoot && config.wifiConfigSyncEnabled && !wifi.isSyncing,
                        accentColor = colors.primary,
                        onClick = { onAction(AppUiAction.TriggerWifiSync) },
                    )
                    if (wifi.isSyncing) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun formatWifiSyncTime(epochMs: Long): String =
    wifiSyncTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
