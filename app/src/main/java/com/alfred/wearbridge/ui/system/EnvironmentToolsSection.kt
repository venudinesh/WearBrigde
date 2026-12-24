package com.alfred.wearbridge.ui.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.EnvironmentReadinessHeroCard
import com.alfred.wearbridge.ui.compat.HookCompatOverviewCard
import com.alfred.wearbridge.ui.compat.SupportedAppMatrixSection
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

/**
 * Unified Environment & Software Adaptation workbench:
 * - Top device profile & readiness KPI hero card ([EnvironmentReadinessHeroCard])
 * - 3-group software adaptation range & installed version comparison matrix ([SupportedAppMatrixSection])
 * - Galaxy Watch + LSPosed framework utilities and DND permission controls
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
    val rootHint = if (rootOk) null else "Root required"
    val dndReady = report.dndOk
    val adaptation = state.adaptationState

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.SectionGap),
    ) {
        EnvironmentReadinessHeroCard(
            state = state,
            onAction = onAction,
            onOpenSetup = onOpenSetup,
        )

        if (adaptation != null) {
            SupportedAppMatrixSection(
                adaptation = adaptation,
                hookCompat = state.hookCompat,
                isModuleActive = state.isModuleActive,
                onAction = onAction,
                onInspectApp = { appId -> onAction(AppUiAction.InspectSupportedApp(appId)) },
            )
        } else {
            HookCompatOverviewCard(
                compat = state.hookCompat,
                isModuleActive = state.isModuleActive,
                onAction = onAction,
                onInspectPackage = onInspectCompatPackage,
            )
        }

        Column {
            SectionHeader(
                title = "Watches and Frame Tools",
                subtitle = report.pluginVersion?.let { "Plug-in $it" },
            )
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard {
                BridgeActionRow(
                    title = "Check for watch firmware updates",
                    summary = rootHint,
                    summaryMaxLines = 1,
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.OpenWatchFirmwareUpdate) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Restart watch plug-in",
                    summary = rootHint,
                    summaryMaxLines = 1,
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RestartPlugin) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Open Galaxy Wearable",
                    summary = null,
                    onClick = { onAction(AppUiAction.OpenWearable) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Open LSPosed Manager",
                    summary = rootHint,
                    summaryMaxLines = 1,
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
                badgeContentColor = if (dndReady) colors.onSuccessContainer else colors.onWarningContainer,
                badgeContainerColor = if (dndReady) colors.successContainer else colors.warningContainer,
            )
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard {
                BridgeActionRow(
                    title = "Grant Do Not Disturb permission\u00A0(Root)",
                    summary = rootHint,
                    summaryMaxLines = 1,
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.GrantDndAccess) },
                )
                CardDivider()
                BridgeActionRow(
                    title = "System do not disturb permission settings",
                    summary = null,
                    onClick = { onAction(AppUiAction.OpenDndSettings) },
                )
            }
        }
    }
}
