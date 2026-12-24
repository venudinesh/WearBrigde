package com.alfred.wearbridge.ui.extensions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.apk.WatchApkTransferMode
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.core.watchlink.WatchPluginUiState
import com.alfred.wearbridge.data.update.UpdateDownloader
import com.alfred.wearbridge.data.update.UpdateInfo
import com.alfred.wearbridge.data.update.WatchPluginVersionSource
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.presentation.WatchPluginInstallPhase
import com.alfred.wearbridge.presentation.WatchPluginUpdateState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.TonalWell
import com.alfred.wearbridge.ui.components.WearBridgeIcons
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val watchPluginTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
private val watchPluginShortTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * Channel 2: DirtyFrag Watch Plugin Console (Wear OS Data Layer).
 *
 * Includes:
  * - Connection, certificate verification, and device/version status header (`Update` / `Refresh`)
 * - 7-phase watch plugin APK installation & update manager + [WatchPluginReleaseSheet]
 * - 4 distinct collapsible accordion groups covering all 55+ privileged watch commands ([WatchPluginToolkitSections])
 * - Live streaming & final command output surfaced via sticky [WatchPluginTerminalBar] + [WatchPluginTerminalSheet]
 */
@Composable
fun WatchPluginCard(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenTerminal: () -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val plugin = state.watchPlugin
    val pluginUpdate = state.watchPluginUpdate

    var showReleaseSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onAction(AppUiAction.RefreshWatchPlugin)
        if (!state.watchPluginUpdate.hasChecked && !state.watchPluginUpdate.isChecking) {
            onAction(AppUiAction.CheckWatchPluginUpdate(manual = false))
        }
    }

    val badgeText = when {
        plugin.securityError != null -> "Verification failed"
        plugin.silentApkUploading -> "Transmitting"
        plugin.executing -> "Executing"
        plugin.connected -> "Verified connection"
        plugin.isRefreshing -> "Detecting"
        else -> "Not connected"
    }
    val badgeFg = when {
        plugin.securityError != null -> colors.onDangerContainer
        plugin.silentApkUploading || plugin.executing -> colors.onPrimaryContainer
        plugin.connected -> colors.onSuccessContainer
        plugin.isRefreshing -> colors.onPrimaryContainer
        else -> colors.inkTertiary
    }
    val badgeBg = when {
        plugin.securityError != null -> colors.dangerContainer
        plugin.silentApkUploading || plugin.executing -> colors.primaryContainer
        plugin.connected -> colors.successContainer
        plugin.isRefreshing -> colors.primaryContainer
        else -> colors.well
    }
    val badgeDot = when {
        plugin.securityError != null -> colors.danger
        plugin.silentApkUploading || plugin.executing || plugin.isRefreshing -> colors.primary
        plugin.connected -> colors.success
        else -> null
    }

    val deviceMeta = buildString {
        if (plugin.connected && plugin.model.isNotBlank()) {
            append(plugin.model)
            if (plugin.sdk > 0) {
                append(" · API ")
                append(plugin.sdk)
            }
            if (plugin.appVersion.isNotBlank()) {
                append(" · v")
                append(plugin.appVersion.removePrefix("v").removePrefix("V"))
            }
        } else if (pluginUpdate.installedVersion != null) {
            append(" recorded v")
            append(pluginUpdate.installedVersion.removePrefix("v").removePrefix("V"))
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.CardGap),
    ) {
        Column {
            SectionHeader(title = "Watch-side advanced plug-in")
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))

            SurfaceCard(
                borderColor = if (plugin.securityError != null) {
                    colors.danger.copy(alpha = if (colors.isDark) 0.34f else 0.25f)
                } else {
                    Color.Transparent
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Connection, auth & version header row with quick `Update` / `Refresh` actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill(
                            text = badgeText,
                            contentColor = badgeFg,
                            containerColor = badgeBg,
                            dotColor = badgeDot,
                        )
                        Spacer(Modifier.weight(1f))

                        if (plugin.executing || plugin.silentApkUploading || plugin.isRefreshing) {
                            InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                        }
                        HeaderMiniButton(
                            text = "Terminal",
                            highlighted = false,
                            enabled = true,
                            onClick = onOpenTerminal,
                        )
                        HeaderMiniButton(
                            text = "Refresh",
                            highlighted = false,
                            enabled = !plugin.isRefreshing && !plugin.executing && !plugin.silentApkUploading,
                            onClick = { onAction(AppUiAction.RefreshWatchPlugin) },
                        )
                    }

                    if (deviceMeta.isNotBlank()) {
                        Text(
                            text = deviceMeta,
                            style = type.monoMeta,
                            color = colors.inkTertiary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = sanitizeWatchPluginText(plugin.statusText),
                        style = type.cardSummary,
                        color = if (plugin.securityError != null) colors.danger else colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    plugin.securityError?.let { errorMsg ->
                        InlineCallout(
                            text = errorMsg,
                            tone = CalloutTone.DANGER,
                            icon = MiuixIcons.Info,
                        )
                    }

                    if (plugin.executing || plugin.silentApkUploading || plugin.lastResult != null) {
                        val summaryHint = when {
                            plugin.executing || plugin.silentApkUploading -> {
                                plugin.progressLines.lastOrNull()?.takeIf { it.isNotBlank() }
                                    ?: "Receiving live log from watch…"
                            }

                            plugin.lastResult != null -> {
                                val res = plugin.lastResult
                                val titleText = res.title.ifBlank { res.command?.title ?: "Execution result" }
                                if (res.ok) "Last completed: $titleText" else "Last failed: $titleText"
                            }

                            else -> ""
                        }
                        Text(
                            text = summaryHint,
                            style = type.caption,
                            color = when {
                                plugin.executing || plugin.silentApkUploading -> colors.primary
                                plugin.lastResult?.ok == false -> colors.danger
                                plugin.lastResult?.ok == true -> colors.success
                                else -> colors.inkSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                CardDivider()

                WatchPluginUpdateSubSection(
                    pluginUpdate = pluginUpdate,
                    watchConnected = plugin.connected,
                    onAction = onAction,
                    onOpenDetails = { showReleaseSheet = true },
                )
            }
        }

        // 4 Distinct Collapsible Accordion Groups (55+ Privileged Commands)
        WatchPluginToolkitSections(
            state = state,
            onAction = onAction,
        )
    }

    WatchPluginReleaseSheet(
        show = showReleaseSheet,
        state = state,
        pluginUpdate = pluginUpdate,
        onAction = onAction,
        onDismiss = { showReleaseSheet = false },
    )
}

/**
  * Sticky bottom live terminal log bar anchored above the bottom navigation bar in Segment 2 (`Tools & plug-ins`).
  * Displays latest live streaming output or completed result summary with a 1-tap `Terminal` button.
 */
@Composable
fun WatchPluginTerminalBar(
    plugin: WatchPluginUiState,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val isRunning = plugin.executing || plugin.silentApkUploading
    val lastResult = plugin.lastResult

    val dotColor: Color? = when {
        isRunning -> null
        plugin.securityError != null -> colors.danger
        lastResult != null -> if (lastResult.ok) colors.success else colors.danger
        else -> null
    }

    val lineText = when {
        isRunning -> {
            val latestProgress = plugin.progressLines.lastOrNull { it.isNotBlank() }
            latestProgress ?: plugin.activeCommand?.title?.let { "Running: $it…" } ?: "Running watch command…"
        }

        plugin.securityError != null -> plugin.securityError

        lastResult != null -> {
            val titleText = lastResult.title.ifBlank { lastResult.command?.title ?: "Command completed" }
            val statePrefix = if (lastResult.ok) "Success" else "Failed"
            val timeSuffix = if (lastResult.receivedAtMs > 0L) {
                " · ${formatWatchPluginShortTime(lastResult.receivedAtMs)}"
            } else {
                ""
            }
            "$statePrefix · $titleText$timeSuffix"
        }

        else -> "Terminal ready"
    }

    val textColor = when {
        isRunning -> colors.primary
        plugin.securityError != null -> colors.danger
        lastResult?.ok == false -> colors.danger
        lastResult?.ok == true -> colors.inkPrimary
        else -> colors.inkSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (colors.isDark) 10.dp else 6.dp,
                shape = WearBridgeTokens.WellShape,
                clip = false,
            )
            .clip(WearBridgeTokens.WellShape)
            .background(colors.cardElevated)
            .border(
                width = WearBridgeTokens.HairlineBorder,
                color = if (isRunning) {
                    colors.primary.copy(alpha = 0.45f)
                } else {
                    colors.controlBorder
                },
                shape = WearBridgeTokens.WellShape,
            )
            .clickable(
                role = Role.Button,
                onClick = onOpenTerminal,
            )
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isRunning) {
            InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
        } else if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape),
            )
        } else {
            Icon(
                imageVector = WearBridgeIcons.WatchTerminal,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = colors.inkTertiary,
            )
        }

        Text(
            text = lineText,
            modifier = Modifier.weight(1f),
            style = type.monoMeta,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )

        Box(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(WearBridgeTokens.ChipShape)
                .background(if (isRunning) colors.primarySolid else colors.primaryContainer)
                .clickable(
                    role = Role.Button,
                    onClick = onOpenTerminal,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Terminal",
                style = type.chip.copy(fontWeight = FontWeight.SemiBold),
                color = if (isRunning) colors.onPrimary else colors.onPrimaryContainer,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Full scrollable live terminal sheet for DirtyFrag watch plugin streaming output & completed results,
 * providing 1-tap full copy and clear controls.
 */
@Composable
fun WatchPluginTerminalSheet(
    show: Boolean,
    plugin: WatchPluginUiState,
    onAction: (AppUiAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val isRunning = plugin.executing || plugin.silentApkUploading
    val result = plugin.lastResult

    WindowBottomSheet(
        show = show,
        title = "Watch plug-in terminal log",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    isRunning -> {
                        StatusPill(
                            text = plugin.activeCommand?.title ?: "Command running",
                            contentColor = colors.onPrimaryContainer,
                            containerColor = colors.primaryContainer,
                            dotColor = colors.primary,
                        )
                    }

                    result != null -> {
                        StatusPill(
                            text = if (result.ok) "Succeeded" else "Failed",
                            contentColor = if (result.ok) colors.onSuccessContainer else colors.onDangerContainer,
                            containerColor = if (result.ok) colors.successContainer else colors.dangerContainer,
                            dotColor = if (result.ok) colors.success else colors.danger,
                        )
                    }

                    else -> {
                        StatusPill(
                            text = if (plugin.connected) "Connected and ready" else "Not connected",
                            contentColor = if (plugin.connected) colors.onSuccessContainer else colors.inkTertiary,
                            containerColor = if (plugin.connected) colors.successContainer else colors.well,
                            dotColor = if (plugin.connected) colors.success else null,
                        )
                    }
                }

                if (plugin.connected && plugin.model.isNotBlank()) {
                    StatusPill(
                        text = plugin.model,
                        contentColor = colors.inkSecondary,
                        containerColor = colors.well,
                    )
                }

                if (result != null && result.receivedAtMs > 0L) {
                    Text(
                        text = formatWatchPluginTime(result.receivedAtMs),
                        style = type.monoMeta,
                        color = colors.inkTertiary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (isRunning) {
                val streamText = if (plugin.progressLines.isNotEmpty()) {
                    plugin.progressLines.joinToString("\n")
                } else {
                    "Command sent; waiting for real-time log from the watch…"
                }
                LogPreviewBox(
                    text = streamText,
                    autoScrollToEnd = true,
                )
            } else if (result != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = result.title.ifBlank { result.command?.title ?: "Execution result" },
                        style = type.rowTitle,
                        color = if (result.ok) colors.inkPrimary else colors.danger,
                    )
                    if (result.summary.isNotBlank()) {
                        Text(
                            text = result.summary,
                            style = type.cardSummary,
                            color = colors.inkSecondary,
                        )
                    }
                    if (result.text.isNotBlank()) {
                        LogPreviewBox(
                            text = result.text,
                            autoScrollToEnd = false,
                        )
                    }
                }
            } else {
                TonalWell(
                    cornerRadius = WearBridgeTokens.WellRadius,
                    containerColor = colors.well,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "No command output yet. Expand the four tool groups below and run any watch command; live progress and full returned logs will appear here.",
                        style = type.cardSummary,
                        color = colors.inkSecondary,
                    )
                }
            }

            val copyPayload = when {
                isRunning && plugin.progressLines.isNotEmpty() -> plugin.progressLines.joinToString("\n")
                result != null -> buildString {
                    appendLine(result.title)
                    if (result.summary.isNotBlank()) {
                        appendLine(result.summary)
                    }
                    if (result.text.isNotBlank()) {
                        appendLine()
                        append(result.text)
                    }
                }.trim()

                else -> ""
            }

            val hasClear = !isRunning && result != null
            val hasCopy = copyPayload.isNotBlank()
            if (hasClear || hasCopy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasClear) {
                        TextButton(
                            text = "Clear log",
                            onClick = { onAction(AppUiAction.ClearWatchPluginResult) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (hasCopy) {
                        TextButton(
                            text = "Copy full results",
                            onClick = {
                                onAction(
                                    AppUiAction.CopyText(
                                        label = "Watch plugin results",
                                        text = copyPayload,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderMiniButton(
    text: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(WearBridgeTokens.ChipShape)
            .alpha(if (enabled) 1f else 0.42f)
            .background(if (highlighted) colors.primaryContainer else colors.well)
            .border(
                width = WearBridgeTokens.HairlineBorder,
                color = if (highlighted) colors.primary.copy(alpha = 0.35f) else colors.controlBorder,
                shape = WearBridgeTokens.ChipShape,
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = type.chip.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlighted) colors.onPrimaryContainer else colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WatchPluginUpdateSubSection(
    pluginUpdate: WatchPluginUpdateState,
    watchConnected: Boolean,
    onAction: (AppUiAction) -> Unit,
    onOpenDetails: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val latest = pluginUpdate.latestRelease
    val phase = pluginUpdate.installPhase
    val installedVer = pluginUpdate.installedVersion

    val statusPill = when {
        pluginUpdate.isChecking -> Triple("Under detection", colors.onPrimaryContainer, colors.primaryContainer)
        phase is WatchPluginInstallPhase.Downloading -> Triple(
            phase.percent?.let { "$it%" } ?: "Downloading",
            if (latest?.isPrerelease == true) colors.onWarningContainer else colors.onPrimaryContainer,
            if (latest?.isPrerelease == true) colors.warningContainer else colors.primaryContainer,
        )

        phase is WatchPluginInstallPhase.Verifying -> Triple("Checking", colors.onPrimaryContainer, colors.primaryContainer)
        phase is WatchPluginInstallPhase.Pushing -> Triple(
            if (phase.transport.label.isNotEmpty()) "${phase.transport.label} is being pushed" else "Pushing",
            colors.onPrimaryContainer,
            colors.primaryContainer,
        )

        phase is WatchPluginInstallPhase.Pushed -> Triple("Pushed", colors.onSuccessContainer, colors.successContainer)
        phase is WatchPluginInstallPhase.Failed -> Triple("Operation failed", colors.onDangerContainer, colors.dangerContainer)
        latest != null && installedVer != null && pluginUpdate.hasUpdate -> Triple(
            "There is an update ${latest.tag}",
            if (latest.isPrerelease) colors.onWarningContainer else colors.onPrimaryContainer,
            if (latest.isPrerelease) colors.warningContainer else colors.primaryContainer,
        )

        latest != null && installedVer == null -> Triple(
            "Installable ${latest.tag}",
            if (latest.isPrerelease) colors.onWarningContainer else colors.onPrimaryContainer,
            if (latest.isPrerelease) colors.warningContainer else colors.primaryContainer,
        )

        latest != null && !pluginUpdate.hasUpdate -> Triple("Already the latest", colors.onSuccessContainer, colors.successContainer)
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Plug-in installation & updates",
                modifier = Modifier.weight(1f),
                style = type.rowTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (pluginUpdate.isBusy) {
                InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
            }
            if (statusPill != null) {
                StatusPill(
                    text = statusPill.first,
                    contentColor = statusPill.second,
                    containerColor = statusPill.third,
                )
            }
        }
        if (latest?.isPrerelease == true) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MicroBadge(
                    text = "Beta channel",
                    contentColor = colors.onWarningContainer,
                    containerColor = colors.warningContainer,
                )
            }
        }

        when (phase) {
            is WatchPluginInstallPhase.Downloading -> {
                val accentColor = if (latest?.isPrerelease == true) colors.warning else colors.primary
                val targetProgress = phase.progress ?: 0f
                val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    label = "watch_plugin_download_progress",
                )
                TonalWell(
                    cornerRadius = WearBridgeTokens.WellRadius,
                    containerColor = colors.well,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (phase.downloadedBytes > 0L) {
                                "Downloading watch plug-in ${phase.tag}…"
                            } else {
                                "Connecting to GitHub download server..."
                            },
                            modifier = Modifier.weight(1f),
                            style = type.caption,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        phase.percent?.let { percent ->
                            Text(
                                text = "$percent%",
                                style = type.monoMeta,
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (phase.progress != null) {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(WearBridgeTokens.PillShape)
                                .background(colors.gaugeTrack),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(WearBridgeTokens.PillShape)
                                    .background(accentColor),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val downloadedText = UpdateDownloader.formatByteSize(phase.downloadedBytes)
                        val sizeText = if (phase.totalBytes > 0L) {
                            "$downloadedText / ${UpdateDownloader.formatByteSize(phase.totalBytes)}"
                        } else {
                            "Downloaded $downloadedText"
                        }
                        Text(
                            text = sizeText,
                            modifier = Modifier.weight(1f),
                            style = type.monoMeta,
                            color = colors.inkSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (phase.bytesPerSecond > 0L) {
                            Text(
                                text = "${UpdateDownloader.formatByteSize(phase.bytesPerSecond)}/s",
                                style = type.monoMeta,
                                color = colors.inkTertiary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            is WatchPluginInstallPhase.Verifying -> {
                InlineCallout(
                    text = "Verifying SHA-256 digest and APK signature integrity for ${phase.tag}...",
                    tone = CalloutTone.INFO,
                    icon = MiuixIcons.Info,
                )
            }

            is WatchPluginInstallPhase.Pushing -> {
                InlineCallout(
                    text = phase.detail,
                    tone = CalloutTone.INFO,
                    icon = MiuixIcons.Info,
                )
            }

            is WatchPluginInstallPhase.Pushed -> {
                InlineCallout(
                    text = "${phase.detail} (${formatWatchPluginTime(phase.pushedAtMs)})",
                    tone = CalloutTone.SUCCESS,
                    icon = MiuixIcons.Info,
                )
            }

            is WatchPluginInstallPhase.Failed -> {
                InlineCallout(
                    text = phase.message,
                    tone = CalloutTone.DANGER,
                    icon = MiuixIcons.Info,
                )
            }

            is WatchPluginInstallPhase.ReadyToPush -> {
                InlineCallout(
                    text = "${phase.tag} The installation package has been cached and ready (${UpdateDownloader.formatByteSize(phase.fileSizeBytes)}). Click the button below to push it to the watch for installation without wireless debugging.",
                    tone = CalloutTone.INFO,
                    icon = MiuixIcons.Info,
                )
            }

            WatchPluginInstallPhase.Idle -> Unit
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
            verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (phase is WatchPluginInstallPhase.Downloading) {
                ActionChip(
                    text = "Cancel download",
                    icon = MiuixIcons.Close,
                    accentColor = colors.inkSecondary,
                    onClick = { onAction(AppUiAction.CancelWatchPluginDownload) },
                )
            } else {
                val installLabel = when {
                    phase is WatchPluginInstallPhase.Verifying -> "Verifying…"
                    phase is WatchPluginInstallPhase.Pushing -> "Pushing..."
                    phase is WatchPluginInstallPhase.Failed && phase.canRetryPushOnly -> "Retry push to watch"
                    phase is WatchPluginInstallPhase.Failed -> "Try downloading and installing again"
                    phase is WatchPluginInstallPhase.ReadyToPush -> "Push installation (${phase.tag})"
                    latest != null && installedVer != null && pluginUpdate.hasUpdate -> "Update watch plugin (${latest.tag})"
                    latest != null && installedVer == null -> "Install watch plugin (${latest.tag})"
                    latest != null -> "Reinstall watch plug-in"
                    else -> "Get and install the watch plugin"
                }
                val highlightInstall = !pluginUpdate.isBusy && (
                    (latest != null && pluginUpdate.hasUpdate) ||
                        !watchConnected ||
                        phase is WatchPluginInstallPhase.ReadyToPush ||
                        phase is WatchPluginInstallPhase.Failed
                    )
                val installAccent = when {
                    !highlightInstall -> colors.inkSecondary
                    latest?.isPrerelease == true && pluginUpdate.hasUpdate -> colors.warning
                    else -> colors.primary
                }
                ActionChip(
                    text = installLabel,
                    icon = MiuixIcons.Update,
                    prominent = highlightInstall,
                    enabled = !pluginUpdate.isBusy,
                    accentColor = installAccent,
                    onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = false)) },
                )
            }

            ActionChip(
                text = if (pluginUpdate.isChecking) "Under detection…" else "Check for updates",
                icon = MiuixIcons.Refresh,
                enabled = !pluginUpdate.isBusy,
                accentColor = colors.inkSecondary,
                onClick = { onAction(AppUiAction.CheckWatchPluginUpdate(manual = true)) },
            )

            if (latest != null) {
                ActionChip(
                    text = "Version details",
                    icon = MiuixIcons.Info,
                    accentColor = colors.inkSecondary,
                    onClick = onOpenDetails,
                )
            } else {
                ActionChip(
                    text = "Release repository",
                    icon = MiuixIcons.Info,
                    accentColor = colors.inkSecondary,
                    onClick = { onAction(AppUiAction.OpenUrl(PackageNames.WATCH_PLUGIN_REPO_URL)) },
                )
            }
        }
    }
}

@Composable
private fun WatchPluginReleaseSheet(
    show: Boolean,
    state: AppUiState,
    pluginUpdate: WatchPluginUpdateState,
    onAction: (AppUiAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val latest: UpdateInfo? = pluginUpdate.latestRelease
    val phase = pluginUpdate.installPhase
    val transferOptions = remember {
        WatchApkTransferMode.entries.map { mode -> ChoiceOption(mode, mode.label) }
    }

    WindowBottomSheet(
        show = show && latest != null,
        title = latest?.let { "Watch plugin ${it.tag}" },
        onDismissRequest = onDismiss,
    ) {
        if (latest != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = if (latest.isPrerelease) "beta version" else "Official version",
                        contentColor = if (latest.isPrerelease) colors.onWarningContainer else colors.onPrimaryContainer,
                        containerColor = if (latest.isPrerelease) colors.warningContainer else colors.primaryContainer,
                    )
                    StatusPill(
                        text = pluginUpdate.installedVersion?.let { ver ->
                            when (pluginUpdate.versionSource) {
                                WatchPluginVersionSource.LIVE_WATCH -> "Watch current v$ver"
                                WatchPluginVersionSource.LAST_PUSHED -> "Last push v$ver"
                                WatchPluginVersionSource.UNKNOWN -> "Current v$ver"
                            }
                        } ?: "Watch version unknown",
                        contentColor = colors.inkSecondary,
                        containerColor = colors.well,
                    )
                    latest.apkSizeBytes?.takeIf { it > 0L }?.let { apkSize ->
                        StatusPill(
                            text = UpdateDownloader.formatByteSize(apkSize),
                            contentColor = colors.inkSecondary,
                            containerColor = colors.well,
                        )
                    }
                    if (latest.publishedAt.isNotBlank()) {
                        Text(
                            text = latest.publishedAt.take(10),
                            style = type.monoMeta,
                            color = colors.inkTertiary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(WearBridgeTokens.WellShape)
                        .background(colors.well)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = latest.notes.ifBlank {
                            "This watch plug-in is released through GitHub Releases. After the download and verification is completed, it can be directly pushed to the watch for installation."
                        },
                        style = type.body,
                        color = colors.inkPrimary,
                    )
                }

                SurfaceCard {
                    ChoiceChipsRow(
                        title = "push transport channel",
                        summary = null,
                        options = transferOptions,
                        selected = state.watchApkInstall.transferMode,
                        enabled = !pluginUpdate.isBusy,
                        onSelect = { mode -> onAction(AppUiAction.SetWatchApkTransferMode(mode)) },
                    )
                }

                when (phase) {
                    is WatchPluginInstallPhase.Downloading -> {
                        val percentText = phase.percent?.let { " ($it%)" }.orEmpty()
                        InlineCallout(
                            text = "Downloading ${latest.tag}$percentText · ${UpdateDownloader.formatByteSize(phase.downloadedBytes)}",
                            tone = CalloutTone.INFO,
                        )
                        TextButton(
                            text = "Cancel download",
                            onClick = { onAction(AppUiAction.CancelWatchPluginDownload) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is WatchPluginInstallPhase.Verifying -> {
                        InlineCallout(
                            text = "Verifying installation package SHA-256 and signature...",
                            tone = CalloutTone.INFO,
                        )
                    }

                    is WatchPluginInstallPhase.Pushing -> {
                        InlineCallout(
                            text = phase.detail,
                            tone = CalloutTone.INFO,
                        )
                    }

                    is WatchPluginInstallPhase.Pushed -> {
                        InlineCallout(
                            text = phase.detail,
                            tone = CalloutTone.SUCCESS,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "Download again",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = true)) },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "push again",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = false)) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }

                    is WatchPluginInstallPhase.Failed -> {
                        InlineCallout(
                            text = phase.message,
                            tone = CalloutTone.DANGER,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "Download again",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = true)) },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = if (phase.canRetryPushOnly) "Retry push" else "Retry install",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = false)) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }

                    is WatchPluginInstallPhase.ReadyToPush -> {
                        InlineCallout(
                            text = "The installation package is ready (${UpdateDownloader.formatByteSize(phase.fileSizeBytes)}), click to push it to the watch for installation.",
                            tone = CalloutTone.SUCCESS,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "Download again",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = true)) },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "Push & install",
                                onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = false)) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }

                    WatchPluginInstallPhase.Idle -> {
                        val sizeSuffix = latest.apkSizeBytes
                            ?.takeIf { it > 0L }
                            ?.let { "(${UpdateDownloader.formatByteSize(it)})" }
                            .orEmpty()
                        TextButton(
                            text = "Download and push to watch to install $sizeSuffix",
                            onClick = { onAction(AppUiAction.InstallWatchPluginUpdate(forceRedownload = false)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }

                TextButton(
                    text = "Open the GitHub release page (manual/ADB installation supported)",
                    onClick = { onAction(AppUiAction.OpenUrl(latest.releaseUrl)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LogPreviewBox(
    text: String,
    autoScrollToEnd: Boolean = false,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val scrollState = rememberScrollState()
    if (autoScrollToEnd) {
        LaunchedEffect(text) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 100.dp, max = 320.dp)
            .clip(WearBridgeTokens.WellShape)
            .background(colors.well)
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = type.codeMono,
            color = colors.inkSecondary,
        )
    }
}

private fun sanitizeWatchPluginText(raw: String): String {
    return raw.replace("DirtyFrag plugin", "Watch plugin")
        .replace("DirtyFrag", "Watch")
}

private fun formatWatchPluginTime(epochMs: Long): String {
    return watchPluginTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
}

private fun formatWatchPluginShortTime(epochMs: Long): String {
    return watchPluginShortTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
}
