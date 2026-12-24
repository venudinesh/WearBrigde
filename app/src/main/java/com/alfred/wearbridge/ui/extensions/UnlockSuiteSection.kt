package com.alfred.wearbridge.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.compat.compatStatePillColors
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Text

/**
 * Unified Samsung Ecosystem Unlock suite (Segment 0: "Ecosystem Unlock").
 * Organizes all 9 unlock switches into 3 clean, aligned Miuix cards:
  * 1. Samsung wearable & watch plug-ins (3 switches + clean management rows)
  * 2. Samsung Health & Health Monitor (4 switches + quiet medical caption)
  * 3. Samsung Smart Card (2 switches + 5.x Root DB repair aligned on the same left axis)
 */
@Composable
fun UnlockSuiteSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.SectionGap),
    ) {
        WearableUnlockSection(
            state = state,
            onAction = onAction,
            onInspectCompatPackage = onInspectCompatPackage,
        )
        HealthUnlockSection(
            state = state,
            onAction = onAction,
            onInspectCompatPackage = onInspectCompatPackage,
        )
        SpayUnlockSection(
            state = state,
            onAction = onAction,
            onInspectCompatPackage = onInspectCompatPackage,
        )
    }
}

@Composable
fun WearableUnlockSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config
    val canRoot = state.canRunRoot

    val pluginPkg = state.environment.report.pluginPackage
    val pluginCompat = state.hookCompat.packageSummary(pluginPkg)
    val shortPkgName = pluginPkg.substringAfterLast('.')
    val pluginVersionMeta = buildString {
        append(shortPkgName.ifBlank { pluginPkg })
        val ver = pluginCompat?.versionName?.takeIf { pluginCompat.installed && it.isNotBlank() }
        if (ver != null) {
            append(" v")
            append(ver)
        }
    }
    val pluginCompatPill = pluginCompat?.takeIf { it.installed && it.autoDisabledCount > 0 }?.let {
        compatStatePillColors(it)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Samsung wearable & watch plug-ins",
            badgeText = pluginCompatPill?.label,
            badgeContentColor = pluginCompatPill?.fg ?: colors.primary,
            badgeContainerColor = pluginCompatPill?.bg ?: colors.primaryContainer,
            trailing = if (pluginCompatPill == null) {
                {
                    Text(
                        text = pluginVersionMeta,
                        style = type.caption,
                        color = colors.inkTertiary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                null
            },
        )
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Watch manufacturer disguise",
                summary = "Identifies the phone as a Samsung device to the watch and hides non-Samsung restriction prompts",
                checked = config.watchVendorSpoof,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_WATCH_VENDOR_SPOOF,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(watchVendorSpoof = enabled) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Wearable device feature unlock",
                summary = "Enables the wallet and smart card entry points on the watch",
                checked = config.wearableDeviceUnlock,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_WEARABLE_DEVICE_UNLOCK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(wearableDeviceUnlock = enabled) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Wearable store region unlock",
                summary = "Access watch faces and wearable app store content worldwide",
                checked = config.wearableRegionUnlock,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_WEARABLE_REGION_UNLOCK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(wearableRegionUnlock = enabled) })
                },
            )
            if (state.isRootGranted) {
                CardDivider()
                BridgeActionRow(
                    title = "Restart watch plug-in",
                    summary = "Restart the plug-in after toggling these unlocks to take effect immediately",
                    summaryMaxLines = 1,
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RestartPlugin) },
                )
            }
            CardDivider()
            BridgeActionRow(
                title = "Open Galaxy Wearable",
                summary = null,
                onClick = { onAction(AppUiAction.OpenWearable) },
            )
        }
    }
}

@Composable
fun HealthUnlockSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config

    val shealthCompat = state.hookCompat.packageSummary(PackageNames.SHEALTH)
    val shmCompat = state.hookCompat.packageSummary(PackageNames.SHM)
    val healthAlertCount = (shealthCompat?.autoDisabledCount ?: 0) + (shmCompat?.autoDisabledCount ?: 0)

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Samsung Health and Wellness Monitor",
            badgeText = if (healthAlertCount > 0) "$healthAlertCount disabled" else null,
            badgeContentColor = colors.onDangerContainer,
            badgeContainerColor = colors.dangerContainer,
        )
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "ECG & blood pressure region unlock",
                summary = "Removes the region check restriction in Samsung Health Monitor (SHM)",
                checked = config.shmRegionUnlock,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SHM_REGION_UNLOCK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(shmRegionUnlock = enabled) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Lift the age 22 limit",
                summary = "Allows accounts under 22 to start blood pressure and ECG onboarding",
                checked = config.unlockShmAgeGate,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_UNLOCK_SHM_AGE_GATE,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleUnlockShmAgeGate(enabled))
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Samsung Health region unlock",
                summary = "Ignores China-region account restrictions and hides feature limitation prompts",
                checked = config.shealthRegionUnlock,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SHEALTH_REGION_UNLOCK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(shealthRegionUnlock = enabled) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Samsung Health advanced features",
                summary = "Enables Sleep Coaching+, Heart Health and Health Connect",
                checked = config.unlockSHealthAdvanced,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_UNLOCK_SHEALTH_ADVANCED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleUnlockSHealthAdvanced(enabled))
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "ECG and blood pressure data are for reference only and cannot replace professional medical diagnosis.",
            style = type.caption,
            color = colors.inkTertiary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

@Composable
fun SpayUnlockSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val config = state.config
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot
    var showRepairConfirm by remember { mutableStateOf(false) }

    val spayCompat = state.hookCompat.packageSummary(PackageNames.SPAY_GEAR)
    val spayAlertPill = spayCompat?.takeIf { it.installed && it.autoDisabledCount > 0 }?.let {
        compatStatePillColors(it)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Samsung smart card",
            badgeText = spayAlertPill?.label,
            badgeContentColor = spayAlertPill?.fg ?: colors.onDangerContainer,
            badgeContainerColor = spayAlertPill?.bg ?: colors.dangerContainer,
        )
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Skip forced update checks",
                summary = "Avoids popups asking to upgrade to a new version at launch and when adding a card",
                checked = config.spayUpdateCheckDisabled,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SPAY_UPDATE_CHECK_DISABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(spayUpdateCheckDisabled = enabled) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Fix China account sign-in",
                summary = "Fixes missing authentication domains and cached account spinner issues",
                checked = config.spaySkipAccountCheck,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SPAY_SKIP_ACCOUNT_CHECK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.UpdateConfig { it.copy(spaySkipAccountCheck = enabled) })
                },
            )
            CardDivider()
            BridgeActionRow(
                title = "Fix 5.x database crash",
                summary = if (rootOk) {
                    "Recreates missing database tables and preserves existing cards"
                } else {
                    "Root access required"
                },
                summaryMaxLines = 1,
                enabled = canRoot,
                onClick = { showRepairConfirm = true },
            )
        }
    }

    ConfirmDialog(
        show = showRepairConfirm,
        title = "Repair Samsung Smart Card database?",
        summary = "Stops the Samsung Smart Card process and recreates the inbox_message table in spay.db to fix startup crashes after a downgrade or overwrite install to 5.x. Existing cards and account data are preserved.",
        confirmText = "Start repair",
        onConfirm = {
            showRepairConfirm = false
            onAction(AppUiAction.RepairSpayDatabase)
        },
        onDismiss = { showRepairConfirm = false },
    )
}
