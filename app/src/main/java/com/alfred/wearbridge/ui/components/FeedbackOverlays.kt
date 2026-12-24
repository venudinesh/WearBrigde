package com.alfred.wearbridge.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.BuildConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.core.platform.CapabilityId
import com.alfred.wearbridge.core.platform.DeviceCapabilities
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.data.update.UpdateDownloadState
import com.alfred.wearbridge.data.update.UpdateDownloader
import com.alfred.wearbridge.data.update.UpdateInfo
import com.alfred.wearbridge.presentation.TaskFailure
import com.alfred.wearbridge.ui.compat.compatStatePillColors
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Floating progress status capsule displayed while a Root or Health background task is running.
 * Applies `statusBarsPadding()` and safe top spacing so it never overlaps punch-hole cutouts or TopAppBar titles.
 */
@Composable
fun BusyBanner(
    taskTitle: String?,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    AnimatedVisibility(
        visible = taskTitle != null,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 8.dp, start = 16.dp, end = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .shadow(
                    elevation = if (colors.isDark) 8.dp else 6.dp,
                    shape = WearBridgeTokens.PillShape,
                    clip = false,
                )
                .clip(WearBridgeTokens.PillShape)
                .background(colors.cardElevated)
                .border(
                    width = WearBridgeTokens.HairlineBorder,
                    color = colors.controlBorder,
                    shape = WearBridgeTokens.PillShape,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
            Text(
                text = "Executing: ${taskTitle.orEmpty()}…",
                style = WearBridgeTheme.typography.label,
                color = colors.inkPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Monospace scrollable output dialog for a failed Root or health command, with 1-tap copy. */
@Composable
fun FailureDialog(
    failure: TaskFailure?,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    WindowDialog(
        show = failure != null,
        title = failure?.let { "${it.title} failed" },
        onDismissRequest = onDismiss,
    ) {
        val output = failure?.output.orEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(WearBridgeTokens.WellShape)
                .background(colors.well)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            Text(
                text = output.ifBlank { "No detailed log returned." },
                style = type.codeMono,
                color = colors.inkSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "Copy log",
                onClick = { onCopy(output) },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "Got it",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

/** Reusable two-button confirmation dialog. */
@Composable
fun ConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    WindowDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = confirmText,
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

/** Bottom sheet displaying GitHub release notes and in-app APK download/install controls. */
@Composable
fun ReleaseNotesSheet(
    update: UpdateInfo?,
    downloadState: UpdateDownloadState,
    show: Boolean,
    onDownload: (forceRedownload: Boolean) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    WindowBottomSheet(
        show = show && update != null,
        title = update?.let { "New version ${it.tag} found" },
        onDismissRequest = onDismiss,
    ) {
        if (update != null) {
            val accentColor = if (update.isPrerelease) colors.warning else colors.primary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = if (update.isPrerelease) "beta version" else "Official version",
                        contentColor = if (update.isPrerelease) colors.onWarningContainer else colors.onPrimaryContainer,
                        containerColor = if (update.isPrerelease) colors.warningContainer else colors.primaryContainer,
                    )
                    val metaParts = buildList {
                        add("${BuildConfig.VERSION_NAME} → ${update.tag}")
                        update.apkSizeBytes?.takeIf { it > 0L }?.let {
                            add(UpdateDownloader.formatByteSize(it))
                        }
                        if (update.publishedAt.isNotBlank()) {
                            add(update.publishedAt.take(10))
                        }
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        modifier = Modifier.weight(1f),
                        style = type.caption,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .clip(WearBridgeTokens.WellShape)
                        .background(colors.well)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = update.notes.ifBlank {
                            "This version is released via GitHub Releases, and you can download and install the update directly from within the app by clicking the button below."
                        },
                        style = type.body,
                        color = colors.inkPrimary,
                    )
                }

                when (downloadState) {
                    UpdateDownloadState.Idle -> {
                        val sizeSuffix = update.apkSizeBytes
                            ?.takeIf { it > 0L }
                            ?.let { " (${UpdateDownloader.formatByteSize(it)})" }
                            .orEmpty()
                        TextButton(
                            text = "Download update now$sizeSuffix",
                            onClick = { onDownload(false) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }

                    is UpdateDownloadState.Downloading -> {
                        val targetProgress = downloadState.progress ?: 0f
                        val animatedProgress by animateFloatAsState(
                            targetValue = targetProgress,
                            label = "update_download_progress",
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(WearBridgeTokens.WellShape)
                                .background(colors.well)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (downloadState.downloadedBytes > 0L) {
                                        "Downloading the installation package within the app..."
                                    } else {
                                        "Connecting to download server..."
                                    },
                                    modifier = Modifier.weight(1f),
                                    style = type.label,
                                    color = colors.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val percent = downloadState.percent
                                if (percent != null) {
                                    Text(
                                        text = "$percent%",
                                        style = type.monoMeta,
                                        color = accentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                } else {
                                    InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                                }
                            }

                            if (downloadState.progress != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val downloadedText = UpdateDownloader.formatByteSize(downloadState.downloadedBytes)
                                val sizeText = if (downloadState.totalBytes > 0L) {
                                    "$downloadedText / ${UpdateDownloader.formatByteSize(downloadState.totalBytes)}"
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
                                if (downloadState.bytesPerSecond > 0L) {
                                    Text(
                                        text = "${UpdateDownloader.formatByteSize(downloadState.bytesPerSecond)}/s",
                                        style = type.monoMeta,
                                        color = colors.inkTertiary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }

                        TextButton(
                            text = "Cancel download",
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        val sizeText = UpdateDownloader.formatByteSize(downloadState.fileSizeBytes)
                        InlineCallout(
                            text = if (downloadState.needsInstallPermission) {
                                "The installation package is ready ($sizeText), please grant \"Install unknown applications\" permission to WearBridge first"
                            } else {
                                "The installation package has been downloaded ($sizeText), click the button below to install directly"
                            },
                            tone = if (downloadState.needsInstallPermission) {
                                CalloutTone.WARNING
                            } else {
                                CalloutTone.SUCCESS
                            },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "Download again",
                                onClick = { onDownload(true) },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = if (downloadState.needsInstallPermission) "Authorize and install" else "Install now",
                                onClick = onInstall,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }

                    is UpdateDownloadState.Failed -> {
                        InlineCallout(
                            text = "Download failed: ${downloadState.message}",
                            tone = CalloutTone.DANGER,
                        )
                        TextButton(
                            text = "Retry download",
                            onClick = { onDownload(true) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
    }
}

private data class ScopeEntry(
    val name: String,
    val pkg: String,
    val role: String,
    val required: Boolean,
)

private val ScopeEntries = listOf(
    ScopeEntry(
        "Galaxy Watch plug-in (Watch8+)",
        PackageNames.PLUGIN,
        "Two-way Do Not Disturb/Cinema/Clock/Calendar linkage, battery telemetry, Wi-Fi synchronization, camera/recording bridging and wearable unlocking",
        true,
    ),
    ScopeEntry(
        "Galaxy Watch7 plug-in",
        PackageNames.PLUGIN_WATCH7,
        "Watch7 full set of two-way sync, battery telemetry, Wi-Fi sync, camera/recording bridge and wearable unlocking",
        true,
    ),
    ScopeEntry(
        "Galaxy Watch6 plug-in",
        PackageNames.PLUGIN_WATCH6,
        "Watch6 full set of two-way sync, battery telemetry, Wi-Fi sync, camera/recording bridge and wearable unlocking",
        true,
    ),
    ScopeEntry(
            "Galaxy Watch5 plug-in",
        PackageNames.HEART_PLUGIN,
            "Watch5/5 Pro: full two-way sync, battery telemetry, Wi-Fi sync, camera/recording bridge and wearable unlock",
        true,
    ),
    ScopeEntry(
        "Galaxy Watch plug-in (Watch4/FE)",
        PackageNames.WATER_PLUGIN,
            "Watch4/FE (and some older Watch models): full two-way sync, battery telemetry, Wi-Fi sync, camera/recording bridge and wearable unlock",
        true,
    ),
    ScopeEntry(
        "Xiaomi Clock",
        PackageNames.DESKCLOCK,
        "Two-way synchronization of mobile alarm clock, countdown and world clock, ring reminder push and watch side control",
        false,
    ),
    ScopeEntry(
        "Samsung Health",
        PackageNames.SHEALTH,
        "Unlocking of China region and advanced features, headless export of health and sports data of 21 types of watches",
        false,
    ),
    ScopeEntry(
        "Samsung Health Monitor",
        PackageNames.SHM,
        "ECG and blood pressure monitoring region unlocking and optional age restriction lifting",
        false,
    ),
    ScopeEntry(
        "Samsung Smart Card (Gear)",
        PackageNames.SPAY_GEAR,
        "Device unlocking, skipped update detection and account token repair",
        false,
    ),
    ScopeEntry(
        "Xiaomi Sports Health",
        PackageNames.MI_HEALTH,
        "Headless background writing of 21 categories of watch health, exercise, and sleep data",
        false,
    ),
    ScopeEntry(
        "System Bluetooth (AOSP / OEM)",
        PackageNames.BLUETOOTH,
        "Announce the real-time battery and charging status of the watch to the system Bluetooth (Bluetooth settings, status bar and battery widget)",
        false,
    ),
    ScopeEntry(
        "System Bluetooth (Google Mainline)",
        PackageNames.GOOGLE_BLUETOOTH,
        "System Bluetooth battery broadcast service for Pixel / GMS Mainline devices",
        false,
    ),
)

/** Bottom sheet listing applicable LSPosed scope packages with live install/compat badges and 1-tap copy actions. */
@Composable
fun ScopeInfoSheet(
    show: Boolean,
    onCopyPackage: (label: String, pkg: String) -> Unit,
    onDismiss: () -> Unit,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    capabilities: DeviceCapabilities = DeviceCapabilities.unknown(),
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val isXiaomi = capabilities.profile.isXiaomiRom
    val showMiHealth = isXiaomi || capabilities.isAvailable(CapabilityId.HEALTH_SINK_MI_HEALTH)
    val btHostPkg = capabilities.hostPackageOf(CapabilityId.BT_BATTERY_BROADCAST)

    val visibleEntries = ScopeEntries.filter { entry ->
        when (entry.pkg) {
            PackageNames.DESKCLOCK -> isXiaomi
            PackageNames.MI_HEALTH -> showMiHealth
            PackageNames.BLUETOOTH -> btHostPkg == null || btHostPkg == PackageNames.BLUETOOTH
            PackageNames.GOOGLE_BLUETOOTH -> btHostPkg == PackageNames.GOOGLE_BLUETOOTH
            else -> true
        }
    }

    WindowBottomSheet(
        show = show,
        title = "LSPosed scope list",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = "This device supports ${visibleEntries.size} scopes (check the watch plug-in for the installed watch model); after enabling the module or changing scopes, restart the phone for Hooks to take effect.",
                style = type.cardSummary,
                color = colors.inkSecondary,
            )
            Spacer(Modifier.height(12.dp))
            visibleEntries.forEachIndexed { index, entry ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = WearBridgeTokens.DividerThickness,
                        color = colors.divider,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = entry.name,
                                modifier = Modifier.weight(1f, fill = false),
                                style = type.rowTitle,
                                color = colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StatusPill(
                                text = if (entry.required) "required" else "Expand",
                                contentColor = if (entry.required) colors.onPrimaryContainer else colors.inkSecondary,
                                containerColor = if (entry.required) colors.primaryContainer else colors.well,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        val pkgCompat = hookCompat.packageSummary(entry.pkg)
                        val versionSuffix = pkgCompat?.versionName?.takeIf { pkgCompat.installed }?.let { " v$it" }.orEmpty()
                        Text(
                            text = "${entry.pkg}$versionSuffix",
                            style = type.monoMeta,
                            color = colors.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pkgCompat != null) {
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val compatPill = compatStatePillColors(pkgCompat)
                                MicroBadge(
                                    text = compatPill.label,
                                    contentColor = compatPill.fg,
                                    containerColor = compatPill.bg,
                                )
                                when (pkgCompat.inLspScope) {
                                    true -> MicroBadge(
                                        text = "Scope checked",
                                        contentColor = colors.onSuccessContainer,
                                        containerColor = colors.successContainer,
                                    )

                                    false -> {
                                        if (pkgCompat.installed) {
                                            MicroBadge(
                                                text = "Scope is not checked",
                                                contentColor = colors.onWarningContainer,
                                                containerColor = colors.warningContainer,
                                            )
                                        }
                                    }

                                    null -> Unit
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = entry.role,
                            style = type.caption,
                            color = colors.inkSecondary,
                        )
                    }
                    ActionChip(
                        text = "Copy",
                        icon = MiuixIcons.Copy,
                        onClick = { onCopyPackage(entry.name, entry.pkg) },
                    )
                }
            }
        }
    }
}
