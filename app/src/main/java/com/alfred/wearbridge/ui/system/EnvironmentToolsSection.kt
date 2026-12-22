package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.data.environment.CheckItem
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.HookCompatOverviewCard
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.PillarHeaderCard
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Settings

/**
 * Environment readiness overview, Galaxy Watch + LSPosed framework utilities,
 * and DND / base permissions for System Segment 0 ("System Environment").
 */
@Composable
fun EnvironmentToolsSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val report = state.environment.report
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot
    val rootHint = if (rootOk) null else "Root access required"
    val dndReady = report.dndOk

    val readinessAccent = when {
        !state.isChecked -> colors.primary
        report.allOk -> colors.primary
        report.requiredOk -> colors.primary
        else -> colors.warning
    }
    val readinessContainer = when {
        !state.isChecked -> colors.primaryContainer
        report.allOk -> colors.primaryContainer
        report.requiredOk -> colors.primaryContainer
        else -> colors.warningContainer
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PillarHeaderCard(
            title = "Operating environment and permissions",
            subtitle = when {
                !state.isChecked -> "Checking system permissions, watch plug-in and module status..."
                report.allOk -> "All ${report.totalCount} checks passed, full-featured suite works best"
                report.requiredOk -> "Core functionality is ready, ${report.totalCount - report.readyCount} recommended optimizations remain"
                else -> "There are required permissions or the module is not ready. Please enter the permission wizard to troubleshoot."
            },
            icon = if (report.allOk) MiuixIcons.Ok else MiuixIcons.Settings,
            accentColor = readinessAccent,
            accentContainer = readinessContainer,
            badgeText = if (state.isChecked) "${report.readyCount}/${report.totalCount}" else null,
            badgeContentColor = readinessAccent,
            badgeContainerColor = readinessContainer,
            badgeDotColor = if (state.isChecked) readinessAccent else null,
            borderActive = report.allOk || (state.isChecked && !report.requiredOk),
            footer = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        text = "Permissions Wizard",
                        prominent = !report.requiredOk,
                        accentColor = if (!report.requiredOk) colors.warning else colors.primary,
                        onClick = onOpenSetup,
                    )
                    if (rootOk && !report.allOk) {
                        ActionChip(
                            text = "Root one-click repair",
                            enabled = canRoot,
                            accentColor = colors.primary,
                            onClick = { onAction(AppUiAction.FixAllWithRoot) },
                        )
                    }
                }
            },
        )

        HookCompatOverviewCard(
            compat = state.hookCompat,
            isModuleActive = state.isModuleActive,
            onAction = onAction,
            onInspectPackage = onInspectCompatPackage,
        )

        Column {
            SectionHeader(
                title = "Watches and Frame Tools",
                subtitle = report.pluginVersion?.let { "Current watch plugin version $it" }
                    ?: "Galaxy Wearable watch plug-in not detected",
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                BridgeActionRow(
                    title = "Check for watch firmware updates",
                    summary = rootHint ?: "Directly invoke the watch firmware check page (Root) built into the plug-in",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.OpenWatchFirmwareUpdate) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Restart watch plug-in",
                    summary = rootHint ?: "Stop the plug-in and open Galaxy Wearable and pull it up again to let Hook reload (Root)",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RestartPlugin) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Open Galaxy Wearable",
                    summary = "Check the watch connection status or manually pull up the plug-in",
                    onClick = { onAction(AppUiAction.OpenWearable) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Open LSPosed Manager",
                    summary = rootHint ?: "View module activation status, scope and framework logs (Root)",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.OpenLsposedManager) },
                )
            }
        }

        Column {
            SectionHeader(
                title = "Do Not Disturb and Basic Permissions",
                badgeText = when {
                    dndReady -> "granted"
                    state.isChecked -> "To be awarded"
                    else -> null
                },
                badgeContentColor = if (dndReady) colors.primary else colors.warning,
                badgeContainerColor = if (dndReady) colors.primaryContainer else colors.warningContainer,
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                BridgeActionRow(
                    title = "Grant Do Not Disturb permission",
                    summary = rootHint ?: if (report[CheckItem.DND_PLUGIN] == true && report[CheckItem.DND_APP] == true) {
                        "Both the app and the watch plug-in have been granted (click to re-grant)"
                    } else {
                        "Grant Do Not Disturb permission (Root) to this app and watch plug-in"
                    },
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.GrantDndAccess) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "System do not disturb permission settings",
                    summary = "If you don’t have Root, you can manually grant the Do Not Disturb permission to this app here.",
                    onClick = { onAction(AppUiAction.OpenDndSettings) },
                )
            }
        }
    }
}
