package com.alfred.wearbridge.ui.extensions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.apk.WatchApkTransferMode
import com.alfred.wearbridge.core.contract.PackageNames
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
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val watchPluginTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

/**
 * Watch plugin bridge card for the DirtyFrag Wear OS app (`/Users/alfred/Developer/DirtyFragCheck`).
 *
 * The watch plugin opens into a minimal waiting screen and advertises itself via the Wear OS
 * Data Layer; this card shows the link status and lets the phone trigger watch-side unlock
 * features (starting with Sleep Apnea unlock, which runs the shared environment check first)
 * while streaming live progress and results back.
 */
@Composable
fun WatchPluginCard(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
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
        plugin.securityError != null -> colors.danger
        plugin.silentApkUploading || plugin.executing || plugin.connected -> colors.primary
        else -> colors.inkTertiary
    }
    val badgeBg = when {
        plugin.securityError != null -> colors.dangerContainer
        plugin.silentApkUploading || plugin.executing || plugin.connected -> colors.primaryContainer
        else -> colors.well
    }
    val statusTint = when {
        plugin.securityError != null -> colors.danger
        plugin.silentApkUploading || plugin.executing || plugin.connected -> colors.primary
        else -> colors.inkTertiary
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Watch plug-in",
            badgeText = badgeText,
            badgeContentColor = badgeFg,
            badgeContainerColor = badgeBg,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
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
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(statusTint, CircleShape),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sanitizeWatchPluginText(plugin.statusText),
                            style = type.cardSummary,
                            color = statusTint,
                        )
                        if (plugin.connected && plugin.model.isNotBlank()) {
                            val deviceMeta = buildString {
                                append("Watch:")
                                append(plugin.model)
                                if (plugin.sdk > 0) {
                                    append(" / API ")
                                    append(plugin.sdk)
                                }
                                if (plugin.appVersion.isNotBlank()) {
                                    append(" / v")
                                    append(plugin.appVersion.removePrefix("v").removePrefix("V"))
                                }
                            }
                            Text(
                                text = deviceMeta,
                                style = type.monoMeta,
                                color = colors.inkTertiary,
                            )
                        }
                    }
                    if (plugin.executing || plugin.silentApkUploading || plugin.isRefreshing) {
                        InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                    }
                }

                plugin.securityError?.let { errorMsg ->
                    InlineCallout(
                        text = errorMsg,
                        tone = CalloutTone.DANGER,
                        icon = MiuixIcons.Info,
                    )
                }

                if ((plugin.executing || plugin.silentApkUploading) && plugin.progressLines.isNotEmpty()) {
                    LogPreviewBox(
                        text = plugin.progressLines.joinToString("\n"),
                        autoScrollToEnd = true,
                    )
                }

                plugin.lastResult?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = (if (result.ok) "✓ " else "✗ ") + result.title.ifBlank {
                                    result.command?.title ?: "Execution result"
                                },
                                modifier = Modifier.weight(1f),
                                style = type.tileTitle,
                                color = if (result.ok) colors.primary else colors.danger,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (result.receivedAtMs > 0L) {
                                Text(
                                    text = formatWatchPluginTime(result.receivedAtMs),
                                    style = type.monoMeta,
                                    color = colors.inkTertiary,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                        if (result.summary.isNotBlank()) {
                            Text(
                                text = result.summary,
                                style = type.cardSummary,
                                color = colors.inkSecondary,
                            )
                        }
                        if (result.text.isNotBlank()) {
                            LogPreviewBox(text = result.text)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (result.text.isNotBlank()) {
                                ActionChip(
                                    text = "Copy full results",
                                    icon = MiuixIcons.Copy,
                                    accentColor = colors.inkSecondary,
                                    onClick = {
                                        onAction(
                                            AppUiAction.CopyText(
                                                label = "Watch plugin results",
                                                text = buildString {
                                                    appendLine(result.title)
                                                    if (result.summary.isNotBlank()) appendLine(result.summary)
                                                    if (result.text.isNotBlank()) appendLine().append(result.text)
                                                }.trim(),
                                            ),
                                        )
                                    },
                                )
                            }
                            if (!plugin.executing) {
                                ActionChip(
                                    text = "Clear",
                                    icon = MiuixIcons.Close,
                                    accentColor = colors.inkSecondary,
                                    onClick = { onAction(AppUiAction.ClearWatchPluginResult) },
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionChip(
                        text = if (plugin.isRefreshing) "Detecting…" else "Refresh connection",
                        icon = MiuixIcons.Refresh,
                        enabled = !plugin.isRefreshing && !plugin.executing && !plugin.silentApkUploading,
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.RefreshWatchPlugin) },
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

        Spacer(Modifier.height(14.dp))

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
        pluginUpdate.isChecking -> Triple("Under detection", colors.primary, colors.primaryContainer)
        phase is WatchPluginInstallPhase.Downloading -> Triple(
            phase.percent?.let { "$it%" } ?: "Downloading",
            if (latest?.isPrerelease == true) colors.warning else colors.primary,
            if (latest?.isPrerelease == true) colors.warningContainer else colors.primaryContainer,
        )
        phase is WatchPluginInstallPhase.Verifying -> Triple("Checking", colors.primary, colors.primaryContainer)
        phase is WatchPluginInstallPhase.Pushing -> Triple(
            if (phase.transport.label.isNotEmpty()) "${phase.transport.label} is being pushed" else "Pushing",
            colors.primary,
            colors.primaryContainer,
        )
        phase is WatchPluginInstallPhase.Pushed -> Triple("Pushed", colors.primary, colors.primaryContainer)
        phase is WatchPluginInstallPhase.Failed -> Triple("Operation failed", colors.danger, colors.dangerContainer)
        latest != null && installedVer != null && pluginUpdate.hasUpdate -> Triple(
            "There is an update ${latest.tag}",
            if (latest.isPrerelease) colors.warning else colors.primary,
            if (latest.isPrerelease) colors.warningContainer else colors.primaryContainer,
        )
        latest != null && installedVer == null -> Triple(
            "Installable ${latest.tag}",
            if (latest.isPrerelease) colors.warning else colors.primary,
            if (latest.isPrerelease) colors.warningContainer else colors.primaryContainer,
        )
        latest != null && !pluginUpdate.hasUpdate -> Triple("Already the latest", colors.primary, colors.primaryContainer)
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
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Watch plug-in installation and update",
                    modifier = Modifier.weight(1f, fill = false),
                    style = type.tileTitle,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (latest?.isPrerelease == true) {
                    MicroBadge(
                        text = "beta version",
                        contentColor = colors.warning,
                        containerColor = colors.warningContainer,
                    )
                }
            }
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

        when (phase) {
            is WatchPluginInstallPhase.Downloading -> {
                val accentColor = if (latest?.isPrerelease == true) colors.warning else colors.primary
                val targetProgress = phase.progress ?: 0f
                val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    label = "watch_plugin_download_progress",
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(WearBridgeTokens.ChipShape)
                        .background(colors.well)
                        .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.ChipShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (phase.downloadedBytes > 0L) {
                                "Downloading watch plug-in ${phase.tag}…"
                            } else {
                                "Connecting to GitHub download server..."
                            },
                            style = type.caption,
                            color = colors.inkPrimary,
                        )
                        phase.percent?.let { percent ->
                            Text(
                                text = "$percent%",
                                style = type.monoMeta,
                                color = accentColor,
                            )
                        }
                    }
                    if (phase.progress != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(WearBridgeTokens.MicroBadgeShape)
                                .background(colors.divider),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(WearBridgeTokens.MicroBadgeShape)
                                    .background(accentColor),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val downloadedText = UpdateDownloader.formatByteSize(phase.downloadedBytes)
                        val sizeText = if (phase.totalBytes > 0L) {
                            "$downloadedText / ${UpdateDownloader.formatByteSize(phase.totalBytes)}"
                        } else {
                            "Downloaded $downloadedText"
                        }
                        Text(
                            text = sizeText,
                            style = type.monoMeta,
                            color = colors.inkSecondary,
                        )
                        if (phase.bytesPerSecond > 0L) {
                            Text(
                                text = "${UpdateDownloader.formatByteSize(phase.bytesPerSecond)}/s",
                                style = type.monoMeta,
                                color = colors.inkTertiary,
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                val installAccent = if (latest?.isPrerelease == true && pluginUpdate.hasUpdate) {
                    colors.warning
                } else {
                    colors.primary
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
            val accentColor = if (latest.isPrerelease) colors.warning else colors.primary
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
                        contentColor = accentColor,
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
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(WearBridgeTokens.TileShape)
                        .background(colors.well)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = latest.notes.ifBlank {
                            "This watch plug-in is released through GitHub Releases. After the download and verification is completed, it can be directly pushed to the watch for installation."
                        },
                        style = type.cardSummary,
                        color = colors.inkPrimary,
                    )
                }

                SurfaceCard {
                    ChoiceChipsRow(
                        title = "push transport channel",
                        summary = "Prioritize Wi-Fi Direct transmission for faster transmission, and automatically fall back to Bluetooth if failed",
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
                                text = if (phase.canRetryPushOnly) "Retry push" else "Retry download and installation",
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
                                text = "Push to watch installation",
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
            .heightIn(max = 260.dp)
            .clip(WearBridgeTokens.ChipShape)
            .background(colors.well)
            .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.ChipShape)
            .verticalScroll(scrollState)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = type.monoMeta,
            color = colors.inkSecondary,
        )
    }
}

private fun sanitizeWatchPluginText(raw: String): String =
    raw.replace("DirtyFrag plugin", "Watch plugin")
        .replace("DirtyFrag", "Watch")

private fun formatWatchPluginTime(epochMs: Long): String =
    watchPluginTimeFormatter.format(
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
    )
