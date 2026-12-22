package com.alfred.wearbridge.ui.extensions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.presentation.BridgedHealthCategoryCatalog
import com.alfred.wearbridge.presentation.HealthCategoryGroup
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.PillarHeaderCard
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val QueueCategoryLabels: Map<String, String> =
    BridgedHealthCategoryCatalog.associate { it.key to it.label } + mapOf(
        "active_stages" to "activity stage",
        "mh_intensity" to "medium to high intensity",
        "valid_stand" to "stand",
    )

private val HealthSyncIntervalOptions = SyncConfig.HEALTH_SYNC_INTERVAL_CHOICES.map { (minutes, label) ->
    ChoiceOption(minutes, label)
}

private val autoSyncTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private data class PipelineModeBadge(
    val label: String,
    val contentColor: Color,
    val containerColor: Color,
    val dotColor: Color?,
)

/**
 * Samsung Health -> Mi Health data bridge studio:
 * - Left-accent Instrument Header with 3-node pipeline, last auto-sync status, and quick silent sync CTA
 * - 21-Category Health Bridge Matrix
 * - Background headless auto-sync configuration card
 * - Separated diagnostic & manual operation tools
 * - Inspectable queue & dump telemetry console
 */
@Composable
fun HealthBridgeSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config
    val health = state.healthBridge
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot
    val rootHint = if (rootOk) null else "Root access required"
    var showRawConsole by remember { mutableStateOf(false) }

    val modeBadge = when {
        config.miHealthSync && config.healthAutoSync -> PipelineModeBadge(
            label = "Automatic silent sync",
            contentColor = colors.primary,
            containerColor = colors.primaryContainer,
            dotColor = colors.primary,
        )
        config.miHealthSync -> PipelineModeBadge(
            label = "Manual mode only",
            contentColor = colors.primary,
            containerColor = colors.primaryContainer,
            dotColor = colors.primary,
        )
        else -> PipelineModeBadge(
            label = "Not turned on",
            contentColor = colors.inkTertiary,
            containerColor = colors.well,
            dotColor = null,
        )
    }
    val importStatus = health.lastImportOk ?: health.lastAutoSyncOk

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PillarHeaderCard(
            title = "health data bridge",
            subtitle = "Samsung Health collects ${state.totalHealthCategoryCount} watch data and silently writes it to Xiaomi Sports Health in the background.",
            icon = MiuixIcons.Favorites,
            accentColor = if (config.miHealthSync) colors.primary else colors.inkTertiary,
            accentContainer = if (config.miHealthSync) colors.primaryContainer else colors.well,
            badgeText = modeBadge.label,
            badgeContentColor = modeBadge.contentColor,
            badgeContainerColor = modeBadge.containerColor,
            badgeDotColor = modeBadge.dotColor,
            borderActive = config.miHealthSync,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val shealthCompat = state.hookCompat.packageSummary(PackageNames.SHEALTH)
                    val shealthCompatError = (shealthCompat?.autoDisabledCount ?: 0) > 0
                    val miHealthCompat = state.hookCompat.packageSummary(PackageNames.MI_HEALTH)
                    val miHealthCompatError = (miHealthCompat?.autoDisabledCount ?: 0) > 0
                    PipelineNode(
                        title = "Samsung Health",
                        detail = when {
                            shealthCompatError -> "Compatibility exception"
                            health.hasDump -> "${health.tableCount} table"
                            shealthCompat?.versionName != null -> "v${shealthCompat.versionName}"
                            else -> "To be exported"
                        },
                        active = config.miHealthSync && health.hasDump && !shealthCompatError,
                        accentColor = if (shealthCompatError) colors.danger else colors.primary,
                        accentContainer = if (shealthCompatError) colors.dangerContainer else colors.primaryContainer,
                        error = shealthCompatError,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = colors.inkTertiary,
                    )
                    PipelineNode(
                        title = "sync queue",
                        detail = if (health.totalQueueRecords > 0) "${health.totalQueueRecords} items" else "empty queue",
                        active = health.totalQueueRecords > 0,
                        accentColor = colors.primary,
                        accentContainer = colors.primaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = colors.inkTertiary,
                    )
                    PipelineNode(
                        title = "Xiaomi Health",
                        detail = when {
                            miHealthCompatError -> "Compatibility exception"
                            importStatus == true -> "has been written"
                            importStatus == false -> "write exception"
                            miHealthCompat?.versionName != null -> "v${miHealthCompat.versionName}"
                            else -> "To be imported"
                        },
                        active = importStatus == true && !miHealthCompatError,
                        accentColor = if (importStatus == false || miHealthCompatError) colors.danger else colors.primary,
                        accentContainer = if (importStatus == false || miHealthCompatError) colors.dangerContainer else colors.primaryContainer,
                        error = importStatus == false || miHealthCompatError,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (health.lastAutoSyncAt > 0L) {
                    val statusTint = when (health.lastAutoSyncOk) {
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
                            text = formatAutoSyncTime(health.lastAutoSyncAt),
                            style = type.monoMeta,
                            color = statusTint,
                            maxLines = 1,
                        )
                        Text(
                            text = health.lastAutoSyncSummary?.takeIf { it.isNotBlank() }
                                ?: if (health.lastAutoSyncOk == false) "Background silent synchronization exception" else "Background silent sync completed",
                            modifier = Modifier.weight(1f),
                            style = type.caption,
                            color = statusTint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        text = "Sync now silently",
                        icon = MiuixIcons.Refresh,
                        prominent = rootOk,
                        enabled = canRoot,
                        accentColor = colors.primary,
                        onClick = { onAction(AppUiAction.RunHealthSyncNow) },
                    )
                    ActionChip(
                        text = "refresh queue",
                        enabled = rootOk && !health.isLoadingSummary,
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.RefreshHealthSummary) },
                    )
                }
            },
        )

        // 21-Category Health Bridge Capability Matrix
        val groupedCategories = remember(state.healthCategories) {
            state.healthCategories.groupBy { it.group }
        }
        Column {
            SectionHeader(
                title = "${state.totalHealthCategoryCount} Health-like data bridging capabilities",
                subtitle = if (health.totalQueueRecords > 0) {
                    "There are ${health.totalQueueRecords} records in the current queue, covering ${state.activeHealthCategoryCount}/${state.totalHealthCategoryCount} type of data."
                } else {
                    "Full coverage according to the health dimension, and the number of items in the teamed category is automatically highlighted"
                },
                badgeText = if (state.activeHealthCategoryCount > 0) {
                    "${state.activeHealthCategoryCount}/${state.totalHealthCategoryCount} has data"
                } else {
                    "Full ${state.totalHealthCategoryCount} class"
                },
                badgeContentColor = if (config.miHealthSync) colors.primary else colors.inkTertiary,
                badgeContainerColor = if (config.miHealthSync) colors.primaryContainer else colors.well,
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HealthCategoryGroup.entries.forEachIndexed { index, group ->
                        val items = groupedCategories[group].orEmpty()
                        val groupRecords = items.sumOf { it.queuedCount }
                        if (index > 0) {
                            CardDivider(inset = 0.dp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = group.title,
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = type.label,
                                    color = colors.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                MicroBadge(
                                    text = if (groupRecords > 0) "${items.size} items / $groupRecords items" else "${items.size} items",
                                    contentColor = if (groupRecords > 0) colors.primary else colors.inkTertiary,
                                    containerColor = if (groupRecords > 0) colors.primaryContainer else colors.well,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items.forEach { item ->
                                    val hasQueued = item.queuedCount > 0
                                    StatusPill(
                                        text = if (hasQueued) "${item.label} ${item.queuedCount}" else item.label,
                                        contentColor = if (hasQueued) colors.primary else colors.inkSecondary,
                                        containerColor = if (hasQueued) colors.primaryContainer else colors.well,
                                        dotColor = if (hasQueued) colors.primary else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Auto-Sync Configuration Card
        Column {
            SectionHeader(title = "Background silent synchronization configuration")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                CompatAwareSwitchPreference(
                    title = "Enable Samsung Health Bridge",
                    summary = "Collect Samsung Health watch data through Hook and synchronize it to Xiaomi Sports Health",
                    checked = config.miHealthSync,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_MI_HEALTH_SYNC,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(miHealthSync = v) })
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Automatic silent synchronization in the background",
                    summary = "After the watch is synced to Samsung Health, it will automatically write to Xiaomi Sports Health in the background without cutting into the foreground.",
                    checked = config.healthAutoSync,
                    enabled = config.miHealthSync,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_HEALTH_AUTO_SYNC,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(healthAutoSync = v) })
                    },
                )
                CardDivider()
                ChoiceChipsRow(
                    title = "Timing bottom-up cycle",
                    summary = "Event monitoring has been automatically triggered, and the timing period is used to prevent missing synchronization after the process is killed.",
                    options = HealthSyncIntervalOptions,
                    selected = config.healthSyncIntervalMin,
                    enabled = config.miHealthSync && config.healthAutoSync,
                    accentColor = colors.primary,
                    onSelect = { minutes ->
                        onAction(AppUiAction.UpdateConfig { it.copy(healthSyncIntervalMin = minutes) })
                    },
                )
            }
        }

        // Separated Manual & Diagnostic Operations Card
        Column {
            SectionHeader(
                title = "Manual and diagnostic tools",
                subtitle = if (rootOk) "Execute export and push headlessly without disturbing the foreground application" else "The following operations require Root permissions",
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                BridgeActionRow(
                    title = "Sync now silently",
                    summary = rootHint ?: "Complete incremental export and write to Xiaomi Sports Health without interruption in the background",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RunHealthSyncNow) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Complete export of diagnostic data",
                    summary = rootHint ?: "Headless export of all data tables to JSONL and queue for troubleshooting",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RequestHealthDump) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Resend the queue to Xiaomi Health",
                    summary = rootHint ?: "Headless wake up Xiaomi health background process and import the current queue",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.PushToMiHealth) },
                )
            }
        }

        // Inspectable Telemetry Console
        Column {
            SectionHeader(
                title = "Queue and export details",
                trailing = {
                    if (health.isLoadingSummary) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                    } else {
                        ActionChip(
                            text = "Refresh",
                            icon = MiuixIcons.Refresh,
                            enabled = rootOk && !health.isLoadingSummary,
                            onClick = { onAction(AppUiAction.RefreshHealthSummary) },
                        )
                    }
                },
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard(contentPadding = PaddingValues(16.dp)) {
                if (!rootOk) {
                    Text(
                        text = "Root permission is required to read the export queue status of Samsung Health and Mi Sports Health.",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                    )
                } else if (!health.hasDump && health.queueCounts.isEmpty() && health.lastImportResult == null) {
                    Text(
                        text = "No export results have been detected yet. After executing \"Silent Sync Now\" or waiting for automatic background synchronization, click \"Refresh\" to view the number of records and writing results in each dimension.",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                    )
                } else {
                    if (health.lastDumpAt != null) {
                        Text(
                            text = "Export completed: ${health.lastDumpAt}",
                            style = type.monoMeta,
                            color = colors.inkPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Data table ${health.tableCount}, total ${health.totalRows} rows" +
                                (health.dumpSize?.let { ", occupying $it" } ?: ""),
                            style = type.caption,
                            color = colors.inkSecondary,
                        )
                    }

                    if (health.queueCounts.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            health.queueCounts.entries
                                .filter { it.value > 0 }
                                .forEach { (key, count) ->
                                    val label = QueueCategoryLabels[key] ?: key
                                    StatusPill(
                                        text = "$label $count",
                                        contentColor = colors.primary,
                                        containerColor = colors.primaryContainer,
                                    )
                                }
                        }
                    }

                    if (health.lastImportResult != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Recent import results:",
                            style = type.label,
                            color = colors.inkSecondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = health.lastImportResult,
                            style = type.monoMeta,
                            color = if (health.lastImportOk == false) colors.danger else colors.inkPrimary,
                        )
                    }

                    if (!health.rawSummary.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        ActionChip(
                            text = if (showRawConsole) "Collapse original diagnosis" else "Expand original diagnosis",
                            icon = if (showRawConsole) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                            accentColor = colors.inkSecondary,
                            onClick = { showRawConsole = !showRawConsole },
                        )
                        AnimatedVisibility(visible = showRawConsole) {
                            Column(
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .fillMaxWidth()
                                    .clip(WearBridgeTokens.ChipShape)
                                    .background(colors.well)
                                    .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.ChipShape)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = health.rawSummary,
                                    style = type.monoMeta,
                                    color = colors.inkSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        InlineCallout(
            text = "The LSPosed scope needs to check ${PackageNames.SHEALTH} and ${PackageNames.MI_HEALTH}; after turning on automatic silent synchronization in the background, when the watch data is synchronized to Samsung Health, it will automatically be written to Xiaomi Sports Health in the background.",
            tone = CalloutTone.INFO,
            icon = MiuixIcons.Info,
        )
    }
}

private fun formatAutoSyncTime(epochMs: Long): String =
    autoSyncTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )

@Composable
private fun PipelineNode(
    title: String,
    detail: String,
    active: Boolean,
    accentColor: Color,
    accentContainer: Color,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val highlighted = active || error

    Column(
        modifier = modifier
            .clip(WearBridgeTokens.ChipShape)
            .background(if (highlighted) accentContainer.copy(alpha = if (colors.isDark) 0.55f else 0.72f) else colors.well)
            .border(
                width = WearBridgeTokens.HairlineBorder,
                color = if (highlighted) accentColor.copy(alpha = 0.35f) else colors.cardBorder,
                shape = WearBridgeTokens.ChipShape,
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(accentColor, CircleShape),
                )
            }
            Text(
                text = title,
                style = type.label,
                color = if (highlighted) colors.inkPrimary else colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = detail,
            style = type.microBadge,
            color = if (highlighted) accentColor else colors.inkTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
