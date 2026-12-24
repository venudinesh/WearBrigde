package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.TonalWell
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val GuardIntervalOptions = KeepAliveConfig.GUARD_INTERVAL_CHOICES.map { (minutes, label) ->
    ChoiceOption(minutes, label)
}

private val keepAliveTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * Root Process Keep-Alive Guardian console ("Process keep-alive and anti-freeze"):
  * - Top KPI strip (Running / OOM protection / Frozen) + action bar (Run keep-alive now / Refresh / Restore defaults)
  * - Managed process live status cards with Doze whitelist / Bucket / adj -700 pills
 * - Guard policy configuration switches (5 switches + patrol interval) with full summaries
 * - System battery & autostart 4-entry shortcut card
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
    val rootHint = if (rootOk) null else "Root required"
    val batteryOkCount = listOf(CheckItem.BATTERY_APP, CheckItem.BATTERY_PLUGIN)
        .count { report[it] == true }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.SectionGap),
    ) {
        // Top 3-metric KPI strip + action bar
        SurfaceCard(
            cornerRadius = WearBridgeTokens.CardRadius,
            borderColor = if (ka.frozenCount > 0) {
                colors.warning.copy(alpha = if (colors.isDark) 0.36f else 0.28f)
            } else {
                Color.Transparent
            },
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GuardianKpiTile(
                    label = "Running",
                    value = if (rootOk && ka.totalCount > 0) "${ka.runningCount}/${ka.totalCount}" else "--",
                    valueColor = when {
                        !rootOk || ka.totalCount == 0 -> colors.inkTertiary
                        ka.allCoreRunning -> colors.onSuccessContainer
                        else -> colors.inkPrimary
                    },
                    modifier = Modifier.weight(1f),
                )
                GuardianKpiTile(
                    label = "OOM\u00A0protection",
                    value = if (rootOk && ka.totalCount > 0) "${ka.oomProtectedCount}/${ka.totalCount}" else "--",
                    valueColor = when {
                        !rootOk || ka.totalCount == 0 -> colors.inkTertiary
                        ka.oomProtectedCount > 0 -> colors.primary
                        else -> colors.inkSecondary
                    },
                    modifier = Modifier.weight(1f),
                )
                GuardianKpiTile(
                    label = "frozen",
                    value = if (rootOk && ka.totalCount > 0) "${ka.frozenCount}" else "--",
                    valueColor = when {
                        !rootOk || ka.totalCount == 0 -> colors.inkTertiary
                        ka.frozenCount > 0 -> colors.onWarningContainer
                        else -> colors.onSuccessContainer
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
        }

        // Managed process live status cards
        Column {
            SectionHeader(
                title = "Managed process real-time status",
                trailing = {
                    if (ka.isLoading) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                    } else if (ka.lastRunAt > 0L) {
                        Text(
                            text = "Last ${formatKeepAliveTime(ka.lastRunAt)}",
                            style = type.monoMeta,
                            color = colors.inkTertiary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard(
                contentPadding = PaddingValues(16.dp),
                borderColor = if (ka.frozenCount > 0) {
                    colors.warning.copy(alpha = if (colors.isDark) 0.36f else 0.28f)
                } else {
                    Color.Transparent
                },
            ) {
                if (!rootOk) {
                    Text(
                        text = "Grant Root access to view process status and keep-alive hardening",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (!ka.hasChecked && ka.isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                        Text(
                            text = "Checking process status…",
                            style = type.cardSummary,
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (ka.targets.isEmpty()) {
                    Text(
                        text = "Tap 'Refresh' above to start checking",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    ka.targets.forEachIndexed { index, status ->
                        if (index > 0) {
                            Spacer(Modifier.height(12.dp))
                            CardDivider(inset = 0.dp)
                            Spacer(Modifier.height(12.dp))
                        }
                        TargetStatusRow(status = status)
                    }
                }

                if (ka.lastRunAt > 0L) {
                    val statusTint = when (ka.lastRunOk) {
                        true -> colors.success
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
                            softWrap = false,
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

        // Guard policy configuration switches
        Column {
            SectionHeader(
                title = "Guard strategy configuration",
                badgeText = if (!rootOk) "Root required" else null,
                badgeContentColor = colors.onWarningContainer,
                badgeContainerColor = colors.warningContainer,
            )
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard {
                BridgeSwitchRow(
                    title = "Enable Root keep-alive guard",
                    summary = "Automatically configures battery whitelist, anti-freeze, and scheduled background patrols",
                    summaryMaxLines = 1,
                    checked = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(enabled = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "OOM\u00A0${KeepAliveConfig.TARGET_OOM_ADJ} process protection",
                    summary = "Reduces the chance of being reclaimed by system memory",
                    summaryMaxLines = 1,
                    checked = config.protectOom,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(protectOom = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Watch plug-in disconnected and pulled up without head",
                    summary = "Silently wakes up in the background when the plug-in exits",
                    summaryMaxLines = 1,
                    checked = config.autoRevivePlugin,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(autoRevivePlugin = checked) })
                    },
                )
                CardDivider()
                BridgeSwitchRow(
                    title = "Automatic application keep-alive at boot",
                    summary = null,
                    checked = config.applyOnBoot,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(applyOnBoot = checked) })
                    },
                )
                CardDivider()
                val extendedAppNames = buildList {
                    add("Samsung Health")
                    if (state.showHealthBridge) add("Xiaomi Sports Health")
                    if (state.hasAdaptedClock) add("Xiaomi Clock")
                }.joinToString(", ")
                BridgeSwitchRow(
                    title = "Keep alive extended associated applications at the same time",
                    summary = "Also protects $extendedAppNames",
                    summaryMaxLines = 1,
                    checked = config.includeExtendedApps,
                    enabled = config.enabled,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.UpdateKeepAliveConfig { it.copy(includeExtendedApps = checked) })
                    },
                )
                CardDivider()
                ChoiceChipsRow(
                    title = "Regular inspection and reinforcement cycle",
                    summary = null,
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

        // System battery & optional vendor autostart shortcut card
        Column {
            SectionHeader(
                title = if (state.showAutostartEntry) "System power saving and autostart" else "System power saving and background policy",
                badgeText = if (batteryOkCount == 2) "Optimized" else null,
                badgeContentColor = colors.onSuccessContainer,
                badgeContainerColor = colors.successContainer,
            )
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard {
                BridgeActionRow(
                    title = "Add to battery whitelist with one click",
                    summary = rootHint,
                    summaryMaxLines = 1,
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.ApplyBatteryWhitelist) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Battery and background settings for this app",
                    summary = null,
                    onClick = {
                        onAction(AppUiAction.OpenBatteryConfig(PackageNames.MODULE, "WearBridge"))
                    },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Battery and background settings for the watch plug-in",
                    summary = null,
                    onClick = {
                        onAction(
                            AppUiAction.OpenBatteryConfig(
                                report.pluginPackage,
                                "Galaxy Wearable plugin",
                            ),
                        )
                    },
                )
                if (state.showAutostartEntry) {
                    CardDivider()
                    BridgeActionRow(
                        title = "Self-startup management",
                        summary = null,
                        onClick = { onAction(AppUiAction.OpenAutostart) },
                    )
                }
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
private fun GuardianKpiTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    TonalWell(
        modifier = modifier,
        cornerRadius = WearBridgeTokens.WellRadius,
        containerColor = colors.well,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = type.metricValue,
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                style = type.caption,
                color = colors.inkSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
            colors.onWarningContainer,
            colors.warningContainer,
            colors.warning,
        )

        status.isRunning && status.isOomProtected -> Quad(
            "Running · adj ${status.bestOomAdj}",
            colors.onSuccessContainer,
            colors.successContainer,
            colors.success,
        )

        status.isRunning -> Quad(
            "Running · adj ${status.bestOomAdj ?: "?"}",
            colors.onPrimaryContainer,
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
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    MicroBadge(
                        text = if (status.target.tier == KeepAliveTargetTier.CORE) "Core" else "Extended",
                        contentColor = if (status.target.tier == KeepAliveTargetTier.CORE) {
                            colors.onPrimaryContainer
                        } else {
                            colors.inkSecondary
                        },
                        containerColor = if (status.target.tier == KeepAliveTargetTier.CORE) {
                            colors.primaryContainer
                        } else {
                            colors.well
                        },
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = status.target.packageName,
                    style = type.monoMeta,
                    color = colors.inkTertiary,
                    maxLines = 1,
                    softWrap = false,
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
                text = if (status.inDozeWhitelist) "Doze whitelist" else "Not whitelisted",
                contentColor = if (status.inDozeWhitelist) colors.onSuccessContainer else colors.onWarningContainer,
                containerColor = if (status.inDozeWhitelist) colors.successContainer else colors.warningContainer,
            )
            MicroBadge(
                text = status.standbyBucket.label,
                contentColor = if (status.standbyBucket.isOptimal) colors.onPrimaryContainer else colors.onWarningContainer,
                containerColor = if (status.standbyBucket.isOptimal) colors.primaryContainer else colors.warningContainer,
            )
            MicroBadge(
                text = if (status.backgroundAllowed) "Background allowed" else "Background restricted",
                contentColor = if (status.backgroundAllowed) colors.onSuccessContainer else colors.onWarningContainer,
                containerColor = if (status.backgroundAllowed) colors.successContainer else colors.warningContainer,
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

private fun formatKeepAliveTime(epochMs: Long): String {
    return keepAliveTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
}
