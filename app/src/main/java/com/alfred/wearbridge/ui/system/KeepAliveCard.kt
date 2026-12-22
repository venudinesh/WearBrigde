package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.environment.CheckItem
import com.alfred.wearbridge.data.keepalive.KeepAliveConfig
import com.alfred.wearbridge.data.keepalive.KeepAliveTargetTier
import com.alfred.wearbridge.data.keepalive.TargetKeepAliveStatus
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.BridgeSwitchRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.PillarHeaderCard
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val GuardIntervalOptions = KeepAliveConfig.GUARD_INTERVAL_CHOICES.map { (minutes, label) ->
    ChoiceOption(minutes, label)
}

private val keepAliveTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * Root Process Keep-Alive Guardian segment ("Process Keep-Alive"):
 * - Left-accent Guardian Header with live running/OOM/frozen mini-stats and quick actions
 * - Process monitor card with scannable flags per target process
 * - Guard policy configuration switches & cadence
 * - HyperOS / MIUI battery & autostart shortcuts
 */
@Composable
fun KeepAliveCard(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val report = state.environment.report
    val ka = state.keepAlive
    val config = ka.config
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot
    val rootHint = if (rootOk) null else "Root access required"
    val batteryOkCount = listOf(CheckItem.BATTERY_APP, CheckItem.BATTERY_PLUGIN)
        .count { report[it] == true }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    val (badgeText, badgeFg, badgeBg, badgeDot) = when {
        !rootOk -> Quad("Root required", colors.warning, colors.warningContainer, colors.warning)
        config.enabled && ka.frozenCount > 0 -> Quad("There is a freeze", colors.warning, colors.warningContainer, colors.warning)
        config.enabled && ka.totalCount > 0 -> Quad(
            "Guard ${ka.runningCount}/${ka.totalCount}",
            colors.primary,
            colors.primaryContainer,
            colors.primary,
        )
        config.enabled -> Quad("Already turned on", colors.primary, colors.primaryContainer, colors.primary)
        else -> Quad("Not turned on", colors.inkTertiary, colors.well, null)
    }

    val headerAccent = when {
        ka.frozenCount > 0 -> colors.warning
        config.enabled && rootOk -> colors.primary
        else -> colors.inkTertiary
    }
    val headerContainer = when {
        ka.frozenCount > 0 -> colors.warningContainer
        config.enabled && rootOk -> colors.primaryContainer
        else -> colors.well
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PillarHeaderCard(
            title = "Root process keep alive",
            subtitle = "Doze whitelist / active group / AppOps / OOM ${KeepAliveConfig.TARGET_OOM_ADJ} anti-virus",
            icon = MiuixIcons.Background,
            accentColor = headerAccent,
            accentContainer = headerContainer,
            badgeText = badgeText,
            badgeContentColor = badgeFg,
            badgeContainerColor = badgeBg,
            badgeDotColor = badgeDot,
            borderActive = (config.enabled && rootOk) || ka.frozenCount > 0,
            footer = {
                if (rootOk && ka.totalCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(WearBridgeTokens.ChipShape)
                            .background(colors.well)
                            .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.ChipShape)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GuardianMiniStat(
                            label = "Running",
                            value = "${ka.runningCount}/${ka.totalCount}",
                            valueColor = if (ka.allCoreRunning) colors.primary else colors.inkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .fillMaxHeight()
                                .background(colors.divider),
                        )
                        GuardianMiniStat(
                            label = "OOM anti-killing",
                            value = "${ka.oomProtectedCount}/${ka.totalCount}",
                            valueColor = if (ka.oomProtectedCount > 0) colors.primary else colors.inkSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .fillMaxHeight()
                                .background(colors.divider),
                        )
                        GuardianMiniStat(
                            label = "frozen",
                            value = "${ka.frozenCount}",
                            valueColor = if (ka.frozenCount > 0) colors.warning else colors.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        text = "Execute keep alive immediately",
                        prominent = rootOk,
                        enabled = canRoot,
                        accentColor = colors.primary,
                        onClick = { onAction(AppUiAction.ApplyKeepAliveNow) },
                    )
                    ActionChip(
                        text = if (ka.isLoading) "Refreshing…" else "Refresh",
                        icon = MiuixIcons.Refresh,
                        enabled = rootOk && !ka.isLoading,
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.RefreshKeepAliveStatus) },
                    )
                    ActionChip(
                        text = "Restore default",
                        enabled = canRoot,
                        accentColor = colors.danger,
                        onClick = { showRestoreConfirm = true },
                    )
                }
            },
        )

        // Live Process Monitor Card
        Column {
            SectionHeader(
                title = "Managed process real-time status",
                subtitle = if (ka.totalCount > 0) "Monitored ${ka.totalCount} target apps in total" else null,
                trailing = {
                    if (ka.isLoading) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                    }
                },
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard(
                contentPadding = PaddingValues(16.dp),
                borderColor = when {
                    ka.frozenCount > 0 -> colors.warning.copy(alpha = 0.42f)
                    config.enabled && ka.allCoreRunning -> colors.primary.copy(alpha = 0.30f)
                    else -> colors.cardBorder
                },
            ) {
                if (!rootOk) {
                    Text(
                        text = "After granting Root permission, you can check the core process survival, OOM priority and freezing status in real time, and automatically perform keep-alive reinforcement.",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                    )
                } else if (!ka.hasChecked && ka.isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                        Text(
                            text = "Detecting core process and keepalive policy status...",
                            style = type.cardSummary,
                            color = colors.inkSecondary,
                        )
                    }
                } else if (ka.targets.isEmpty()) {
                    Text(
                        text = "The process status has not been obtained yet. Click \"Refresh\" or \"Keep Alive Now\" above to start detection.",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                    )
                } else {
                    ka.targets.forEachIndexed { index, status ->
                        if (index > 0) {
                            Spacer(Modifier.height(10.dp))
                            CardDivider(inset = 0.dp)
                            Spacer(Modifier.height(10.dp))
                        }
                        TargetStatusRow(status = status)
                    }
                }

                if (ka.lastRunAt > 0L) {
                    val statusTint = when (ka.lastRunOk) {
                        true -> colors.primary
                        false -> colors.danger
                        null -> colors.inkSecondary
                    }
                    Spacer(Modifier.height(12.dp))
                    CardDivider(inset = 0.dp)
                    Spacer(Modifier.height(10.dp))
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
                        Text(
                            text = formatKeepAliveTime(ka.lastRunAt),
                            style = type.monoMeta,
                            color = statusTint,
                            maxLines = 1,
                        )
                        Text(
                            text = ka.lastRunSummary?.takeIf { it.isNotBlank() }
                                ?: if (ka.lastRunOk == false) "Keep alive execution exception" else "Keepalive reinforcement completed",
                            modifier = Modifier.weight(1f),
                            style = type.caption,
                            color = statusTint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Keep-alive configuration controls
        Column {
            SectionHeader(title = "Guard strategy configuration")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                BridgeSwitchRow(
                    title = "Enable Root process keepalive",
                    summary = "Automatically configure Doze whitelist, active groups, background permissions, MIUI auto-start and regular inspection and reinforcement",
                    checked = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(enabled = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Process OOM anti-killing hardening (${KeepAliveConfig.TARGET_OOM_ADJ})",
                    summary = "Set the keep-alive process oom_score_adj to ${KeepAliveConfig.TARGET_OOM_ADJ} to reduce the probability of being recycled by LMKD",
                    checked = config.protectOom,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(protectOom = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Watch plug-in disconnected and pulled up without head",
                    summary = "When the inspection finds that the watch plug-in process exits, it wakes up silently through the background provider to ensure do not disturb and alarm clock ringing reminders",
                    checked = config.autoRevivePlugin,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(autoRevivePlugin = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Automatic application keep-alive at boot",
                    summary = "After the phone restarts, it automatically restores the keep-alive policy and re-registers the guardian task.",
                    checked = config.applyOnBoot,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(applyOnBoot = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Keep alive extended associated applications at the same time",
                    summary = "Additional coverage for installed Samsung Health, Xiaomi Sports Health and system clock",
                    checked = config.includeExtendedApps,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(includeExtendedApps = checked) })
                    },
                )
                CardDivider()
                ChoiceChipsRow(
                    title = "Regular inspection and reinforcement cycle",
                    summary = "Regularly unfreeze and overwrite OOM priorities through system JobScheduler low-cost inspection (no permanent notification bar)",
                    options = GuardIntervalOptions,
                    selected = config.guardIntervalMin,
                    enabled = config.enabled,
                    accentColor = colors.primary,
                    onSelect = { minutes ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(guardIntervalMin = minutes) })
                    },
                )
            }
        }

        InlineCallout(
            text = "The permanent presence of the watch plug-in is the prerequisite for Do Not Disturb linkage and alarm clock ringing to be pushed to the watch. On HyperOS / MIUI, it is recommended to use it in conjunction with \"Power Saving Policy -> Unrestricted\" and \"Auto-Start Management\" below.",
            tone = CalloutTone.INFO,
            icon = MiuixIcons.Info,
        )

        Column {
            SectionHeader(
                title = "System power saving and self-starting",
                subtitle = "HyperOS / MIUI system-level background policy entrance",
                badgeText = if (batteryOkCount == 2) "Optimized" else null,
                badgeContentColor = colors.primary,
                badgeContainerColor = colors.primaryContainer,
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                BridgeActionRow(
                    title = "Add to battery whitelist with one click",
                    summary = rootHint ?: if (batteryOkCount == 2) {
                        "This application and plug-in are already in the Doze whitelist (active groups can be applied again)"
                    } else {
                        "Doze whitelist + active standby group + allow background running (Root)"
                    },
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.ApplyBatteryWhitelist) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "This application’s power saving strategy",
                    summary = "Select \"Unlimited\" in HyperOS / MIUI",
                    onClick = {
                        onAction(AppUiAction.OpenBatteryConfig(PackageNames.MODULE, "WearBridge"))
                    },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Watch plug-in power saving strategy",
                    summary = "The plug-in has no desktop icon. You can directly enter the settings from this entrance.",
                    onClick = {
                        onAction(
                            AppUiAction.OpenBatteryConfig(
                                report.pluginPackage,
                                "Galaxy Wearable plugin",
                            ),
                        )
                    },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Self-startup management",
                    summary = "Allow background auto-launch to reduce HyperOS/MIUI freeze latency",
                    onClick = { onAction(AppUiAction.OpenAutostart) },
                )
            }
        }
    }

    ConfirmDialog(
        show = showRestoreConfirm,
        title = "Restore system default policy?",
        summary = "The Root process keep-alive timing guard will be turned off, and the Doze whitelist, standby group, and background running AppOps of managed applications will be restored to system defaults (running processes will not be forcibly killed).",
        confirmText = "Confirm recovery",
        onConfirm = {
            showRestoreConfirm = false
            onAction(AppUiAction.RestoreKeepAliveDefaults)
        },
        onDismiss = { showRestoreConfirm = false },
    )
}

@Composable
private fun GuardianMiniStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = type.metricCompact,
            color = valueColor,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = type.caption,
            color = colors.inkTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun TargetStatusRow(
    status: TargetKeepAliveStatus,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    val (pillText, pillFg, pillBg, dotColor) = when {
        status.isFrozen -> Quad(
            "frozen",
            colors.warning,
            colors.warningContainer,
            colors.warning,
        )
        status.isRunning && status.isOomProtected -> Quad(
            "Run adj ${status.bestOomAdj}",
            colors.primary,
            colors.primaryContainer,
            colors.primary,
        )
        status.isRunning -> Quad(
            "Run adj ${status.bestOomAdj ?: "?"}",
            colors.primary,
            colors.primaryContainer,
            colors.primary,
        )
        else -> Quad(
            "Not running",
            colors.inkTertiary,
            colors.well,
            null,
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = status.target.label,
                        modifier = Modifier.weight(1f, fill = false),
                        style = type.tileTitle,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (status.target.tier == KeepAliveTargetTier.EXTENDED) {
                        MicroBadge(
                            text = "Expand",
                            contentColor = colors.inkSecondary,
                            containerColor = colors.well,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = status.target.packageName,
                    style = type.monoMeta,
                    color = colors.inkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            StatusPill(
                text = pillText,
                contentColor = pillFg,
                containerColor = pillBg,
                dotColor = dotColor,
            )
        }

        Spacer(Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MicroBadge(
                text = if (status.inDozeWhitelist) "Doze ✓" else "Doze ✗",
                contentColor = if (status.inDozeWhitelist) colors.primary else colors.warning,
                containerColor = if (status.inDozeWhitelist) colors.primaryContainer else colors.warningContainer,
            )
            MicroBadge(
                text = "Group ${status.standbyBucket.label}",
                contentColor = if (status.standbyBucket.isOptimal) colors.primary else colors.warning,
                containerColor = if (status.standbyBucket.isOptimal) colors.primaryContainer else colors.warningContainer,
            )
            MicroBadge(
                text = if (status.backgroundAllowed) "Backend ✓" else "Backstage ✗",
                contentColor = if (status.backgroundAllowed) colors.primary else colors.warning,
                containerColor = if (status.backgroundAllowed) colors.primaryContainer else colors.warningContainer,
            )
            if (status.processes.size > 1) {
                MicroBadge(
                    text = "${status.processes.size} process",
                    contentColor = colors.inkSecondary,
                    containerColor = colors.well,
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

private fun formatKeepAliveTime(epochMs: Long): String =
    keepAliveTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
