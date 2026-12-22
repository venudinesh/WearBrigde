package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.BuildConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.update.UpdateChannel
import com.alfred.wearbridge.data.update.UpdateDownloadState
import com.alfred.wearbridge.data.update.VersionComparator
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.WatchMoonEmblem
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text

/**
 * About WearBridge card: horological brand emblem, build metadata, update channel & checker,
 * LSPosed scope reference sheet trigger, and GitHub repository link.
 */
@Composable
fun AboutUpdateCard(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onOpenScopeSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val update = state.update
    val isCurrentPrerelease = VersionComparator.isPrerelease(BuildConfig.VERSION_NAME)

    Column(modifier = modifier) {
        SectionHeader(title = "About and updates")
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WatchMoonEmblem(size = 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "WearBridge",
                            modifier = Modifier.weight(1f, fill = false),
                            style = type.cardTitle,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusPill(
                            text = if (state.isModuleActive) {
                                "API ${state.environment.report.moduleApi}"
                            } else if (state.isChecked) {
                                "Not activated"
                            } else {
                                "Under inspection"
                            },
                            contentColor = if (state.isModuleActive) colors.primary else colors.inkSecondary,
                            containerColor = if (state.isModuleActive) colors.primaryContainer else colors.well,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            modifier = Modifier.weight(1f, fill = false),
                            style = type.monoMeta,
                            color = colors.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isCurrentPrerelease) {
                            MicroBadge(
                                text = "beta version",
                                contentColor = colors.warning,
                                containerColor = colors.warningContainer,
                            )
                        }
                    }
                }
            }

            CardDivider()

            ChoiceChipsRow(
                title = "update channel",
                summary = "The official version only receives stable releases; the test version can experience Beta pre-release in advance and will be automatically upgraded after the official version is released.",
                options = UpdateChannel.entries.map { ChoiceOption(it, it.label) },
                selected = update.channel,
                onSelect = { channel -> onAction(AppUiAction.SetUpdateChannel(channel)) },
                accentColor = if (update.channel == UpdateChannel.BETA) colors.warning else colors.primary,
            )

            CardDivider()

            val downloadState = update.download
            BridgeActionRow(
                title = "Check for updates",
                summary = when {
                    update.isChecking -> "Checking for updates…"
                    update.available != null -> when (downloadState) {
                        is UpdateDownloadState.Downloading -> {
                            val percentSuffix = downloadState.percent?.let { " $it%" }.orEmpty()
                            "Downloading ${update.available.tag}$percentSuffix"
                        }

                        is UpdateDownloadState.ReadyToInstall ->
                            "${update.available.tag} is ready, click Install"

                        is UpdateDownloadState.Failed ->
                            "${update.available.tag} Download failed, click to try again"

                        UpdateDownloadState.Idle -> "New version ${update.available.tag} found"
                    }

                    else -> update.statusMessage
                },
                showSummary = update.isChecking || update.available != null || !update.statusMessage.isNullOrBlank(),
                endActions = {
                    if (update.isChecking) {
                        InfiniteProgressIndicator(modifier = Modifier.size(18.dp))
                    } else if (update.available != null) {
                        val isBetaUpdate = update.available.isPrerelease
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when (downloadState) {
                                is UpdateDownloadState.Downloading -> {
                                    InfiniteProgressIndicator(modifier = Modifier.size(16.dp))
                                    StatusPill(
                                        text = downloadState.percent?.let { "$it%" } ?: "Downloading",
                                        contentColor = if (isBetaUpdate) colors.warning else colors.primary,
                                        containerColor = if (isBetaUpdate) colors.warningContainer else colors.primaryContainer,
                                    )
                                }

                                is UpdateDownloadState.ReadyToInstall -> {
                                    StatusPill(
                                        text = "To be installed",
                                        contentColor = colors.primary,
                                        containerColor = colors.primaryContainer,
                                    )
                                }

                                is UpdateDownloadState.Failed -> {
                                    StatusPill(
                                        text = "Retry download",
                                        contentColor = colors.danger,
                                        containerColor = colors.dangerContainer,
                                    )
                                }

                                UpdateDownloadState.Idle -> {
                                    if (isBetaUpdate) {
                                        MicroBadge(
                                            text = "beta version",
                                            contentColor = colors.warning,
                                            containerColor = colors.warningContainer,
                                        )
                                    }
                                    StatusPill(
                                        text = update.available.tag,
                                        contentColor = if (isBetaUpdate) colors.warning else colors.primary,
                                        containerColor = if (isBetaUpdate) colors.warningContainer else colors.primaryContainer,
                                    )
                                }
                            }
                        }
                    }
                },
                onClick = {
                    if (update.available != null) {
                        onOpenReleaseNotes()
                    } else {
                        onAction(AppUiAction.CheckUpdate(manual = true))
                    }
                },
            )

            CardDivider()

            BridgeActionRow(
                title = "LSPosed scope list",
                summary = "View ${PackageNames.ALL_HOOK_SCOPES.size} target package names and function descriptions (supports one-click copy)",
                onClick = onOpenScopeSheet,
            )

            CardDivider()

            BridgeActionRow(
                title = "GitHub repository",
                summary = PackageNames.REPO_URL,
                onClick = { onAction(AppUiAction.OpenUrl(PackageNames.REPO_URL)) },
            )
        }
    }
}
