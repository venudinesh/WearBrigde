package com.alfred.wearbridge.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.compat.compatStatePillColors
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.PillarHeaderCard
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Unlock

/**
 * Secondary page content for Galaxy Wearable & Watch Plugin unlocks (3 switches + restart helpers).
 */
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
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot

    val wearableCount = listOf(
        config.watchVendorSpoof,
        config.wearableDeviceUnlock,
        config.wearableRegionUnlock,
    ).count { it }
    val pluginPkg = state.environment.report.pluginPackage
    val pluginCompat = state.hookCompat.packageSummary(pluginPkg)
    val pluginSubtitle = buildString {
        append(pluginPkg)
        pluginCompat?.versionName?.takeIf { pluginCompat.installed }?.let { append(" v$it") }
    }
    val pluginCompatPill = pluginCompat?.takeIf { it.installed && it.autoDisabledCount > 0 }?.let {
        compatStatePillColors(it)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PillarHeaderCard(
            title = "Wear and plug-in unlocking",
            subtitle = "",
            icon = MiuixIcons.Unlock,
            accentColor = if (wearableCount > 0) colors.primary else colors.inkTertiary,
            accentContainer = if (wearableCount > 0) colors.primaryContainer else colors.well,
            badgeText = pluginCompatPill?.label ?: "$wearableCount/3 Unlocked",
            badgeContentColor = pluginCompatPill?.fg ?: if (wearableCount > 0) colors.primary else colors.inkTertiary,
            badgeContainerColor = pluginCompatPill?.bg ?: if (wearableCount > 0) colors.primaryContainer else colors.well,
            badgeDotColor = if (wearableCount > 0) colors.primary else null,
            borderActive = wearableCount > 0,
            footer = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        text = "Restart plugin",
                        icon = MiuixIcons.Refresh,
                        prominent = rootOk,
                        enabled = canRoot,
                        accentColor = colors.primary,
                        onClick = { onAction(AppUiAction.RestartPlugin) },
                    )
                    ActionChip(
                        text = "Open Wearable",
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.OpenWearable) },
                    )
                }
            },
        )

        Column {
            SectionHeader(
                title = "Unlocked items",
                subtitle = pluginSubtitle,
                badgeText = pluginCompatPill?.label ?: "$wearableCount/3",
                badgeContentColor = pluginCompatPill?.fg ?: if (wearableCount > 0) colors.primary else colors.inkTertiary,
                badgeContainerColor = pluginCompatPill?.bg ?: if (wearableCount > 0) colors.primaryContainer else colors.well,
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                CompatAwareSwitchPreference(
                    title = "Watch manufacturer disguise",
                    summary = "Report to the watch as a Samsung phone to avoid the watch prompting that a Samsung device is required",
                    checked = config.watchVendorSpoof,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_WATCH_VENDOR_SPOOF,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(watchVendorSpoof = v) })
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Samsung smart wearable device unlocking",
                    summary = "Run according to the logic of Samsung mobile phone and unlock the wallet and smart card entrance on the watch",
                    checked = config.wearableDeviceUnlock,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_WEARABLE_DEVICE_UNLOCK,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(wearableDeviceUnlock = v) })
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Samsung smart wearable area unlocking",
                    summary = "Treated as a non-Chinese model, watch faces and stores will have global content",
                    checked = config.wearableRegionUnlock,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_WEARABLE_REGION_UNLOCK,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(wearableRegionUnlock = v) })
                    },
                )
                CardDivider()
                BridgeActionRow(
                    title = "Restart the watch plug-in and pull up Wearable",
                    summary = if (rootOk) "Let the manufacturer's disguise and wear unlock take effect immediately (Root)" else "Root access required",
                    enabled = canRoot,
                    onClick = { onAction(AppUiAction.RestartPlugin) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "The manufacturer disguise and wearable unlock switches will take effect after restarting the watch plug-in.",
                style = type.caption,
                color = colors.inkTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * Secondary page content for Samsung Health & Samsung Health Monitor unlocks (4 switches).
 */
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

    val healthUnlockCount = listOf(
        config.shmRegionUnlock,
        config.unlockShmAgeGate,
        config.shealthRegionUnlock,
        config.unlockSHealthAdvanced,
    ).count { it }
    val shealthCompat = state.hookCompat.packageSummary(PackageNames.SHEALTH)
    val shmCompat = state.hookCompat.packageSummary(PackageNames.SHM)
    val healthSubtitle = buildString {
        append(PackageNames.SHEALTH)
        shealthCompat?.versionName?.takeIf { shealthCompat.installed }?.let { append(" v$it") }
        append(" / ")
        append(PackageNames.SHM)
        shmCompat?.versionName?.takeIf { shmCompat.installed }?.let { append(" v$it") }
    }
    val healthAlertCount = (shealthCompat?.autoDisabledCount ?: 0) + (shmCompat?.autoDisabledCount ?: 0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            SectionHeader(
                title = "Samsung Health and Wellness Monitor",
                subtitle = healthSubtitle,
                badgeText = if (healthAlertCount > 0) "$healthAlertCount disabled" else "$healthUnlockCount/4",
                badgeContentColor = if (healthAlertCount > 0) colors.danger else if (healthUnlockCount > 0) colors.primary else colors.inkTertiary,
                badgeContainerColor = if (healthAlertCount > 0) colors.dangerContainer else if (healthUnlockCount > 0) colors.primaryContainer else colors.well,
            )
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                CompatAwareSwitchPreference(
                    title = "Samsung Health Monitor region unlock",
                    summary = "Bypass regional restrictions to make ECG/blood pressure monitoring available; takes effect after reopening SHM",
                    checked = config.shmRegionUnlock,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_SHM_REGION_UNLOCK,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(shmRegionUnlock = v) })
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "SHM age limit lifted (22 years old, optional)",
                    summary = "Skip the 22-year-old age verification of the health monitor as needed, and it will take effect after reopening SHM",
                    checked = config.unlockShmAgeGate,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_UNLOCK_SHM_AGE_GATE,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.ToggleUnlockShmAgeGate(v))
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Samsung Health region unlock",
                    summary = "Ignore restrictions on Samsung accounts in China and hide limited function prompts; it will take effect after restarting Samsung Health",
                    checked = config.shealthRegionUnlock,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_SHEALTH_REGION_UNLOCK,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.UpdateConfig { it.copy(shealthRegionUnlock = v) })
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Samsung Health Advanced Unlock",
                    summary = "Unlocks FlavorUtil, Sleep Guidance+, Heart Health and Health Connect advanced capabilities; takes effect after restarting Samsung Health",
                    checked = config.unlockSHealthAdvanced,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_UNLOCK_SHEALTH_ADVANCED,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { v ->
                        onAction(AppUiAction.ToggleUnlockSHealthAdvanced(v))
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "After the switch is modified, it will take effect the next time the corresponding target application is started.",
                style = type.caption,
                color = colors.inkTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        InlineCallout(
            text = "ECG/blood pressure is a medical reference function, and there are compliance and accuracy risks when used without regional regulatory approval.",
            tone = CalloutTone.INFO,
            icon = MiuixIcons.Info,
        )
    }
}

/**
 * Secondary page content for Samsung Pay / Smart Card (Gear) unlocks & database repair.
 */
@Composable
fun SpayUnlockSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val config = state.config
    val rootOk = state.isRootGranted
    val canRoot = state.canRunRoot
    var showRepairConfirm by remember { mutableStateOf(false) }

    val spayCount = listOf(
        config.spayUpdateCheckDisabled,
        config.spaySkipAccountCheck,
    ).count { it }
    val spayCompat = state.hookCompat.packageSummary(PackageNames.SPAY_GEAR)
    val spaySubtitle = buildString {
        append(PackageNames.SPAY_GEAR)
        spayCompat?.versionName?.takeIf { spayCompat.installed }?.let { append(" v$it") }
    }
    val spayAlertPill = spayCompat?.takeIf { it.installed && it.autoDisabledCount > 0 }?.let {
        compatStatePillColors(it)
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Samsung Pay Gear",
            subtitle = spaySubtitle,
            badgeText = spayAlertPill?.label ?: "$spayCount/2",
            badgeContentColor = spayAlertPill?.fg ?: if (spayCount > 0) colors.primary else colors.inkTertiary,
            badgeContainerColor = spayAlertPill?.bg ?: if (spayCount > 0) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Remove smart card update detection",
                summary = "Skip the mandatory version detection during startup and activation to avoid old versions stuck in network errors",
                checked = config.spayUpdateCheckDisabled,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SPAY_UPDATE_CHECK_DISABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { v ->
                    onAction(AppUiAction.UpdateConfig { it.copy(spayUpdateCheckDisabled = v) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Fix smart card account login and token refresh",
                summary = "Fixed the problem of missing domain names certified by the National Bank of China for non-Samsung mobile phones and the problem of circling caused by no callback when the account has been cached.",
                checked = config.spaySkipAccountCheck,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_SPAY_SKIP_ACCOUNT_CHECK,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { v ->
                    onAction(AppUiAction.UpdateConfig { it.copy(spaySkipAccountCheck = v) })
                },
            )
            CardDivider()
            BridgeActionRow(
                title = "Initialize smart card database (fix 5.x crash)",
                summary = if (rootOk) {
                    "Supplement the missing inbox_message table and retain the existing cards and accounts (Root)"
                } else {
                    "Root access required"
                },
                enabled = canRoot,
                onClick = { showRepairConfirm = true },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "The function unlock switch will take effect the next time the Samsung smart card is started.",
            style = type.caption,
            color = colors.inkTertiary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    ConfirmDialog(
        show = showRepairConfirm,
        title = "Initialize Samsung smart card database?",
        summary = "The Samsung smart card process will be stopped first, and the inbox_message table will be rebuilt for its spay.db to fix the startup crash after downgrading 8.x or overwriting the installation of 5.x. Original card and account data will be retained.",
        confirmText = "Start repair",
        onConfirm = {
            showRepairConfirm = false
            onAction(AppUiAction.RepairSpayDatabase)
        },
        onDismiss = { showRepairConfirm = false },
    )
}
