package com.alfred.wearbridge.ui.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.health.PureJson
import com.alfred.wearbridge.core.watchlink.WatchPluginCommand
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.CollapsibleSectionCard
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.WearBridgeIcons
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.window.WindowDialog

private val silentApkMimeTypes = arrayOf(
    "application/vnd.android.package-archive",
    "application/octet-stream",
)

private data class PendingCommandConfirm(
    val title: String,
    val summary: String,
    val confirmText: String,
    val command: WatchPluginCommand,
    val args: String = "",
)

/**
 * 4 distinct collapsible accordion groups organizing all 55+ watch-side privileged actions:
  * 1. Health monitoring & lab unlocks (SHM 7 + SHealth Labs 4)
  * 2. System protection & app management (OTA 3 + Native Apps 5 + Data Layer Silent APK & Package Manage 5)
  * 3. Power saving & background control (Power Audit/Doze 6 + Bg Suppress & Tier Debloat 7)
  * 4. Mode direct control & system tuning (Compact dual-action mode/tweak rows + segmented presets + Diagnostics 4 + CSC 5)
 *
 * Uses a unified tactile button hierarchy ([ToolkitCommandChip] & uniform [CompactSegmentButton])
 * so peer watch-plugin operations never mix arbitrary solid-blue, pale-blue, and borderless-white chips.
 */
@Composable
fun WatchPluginToolkitSections(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val plugin = state.watchPlugin
    val canSend = plugin.connected &&
        !plugin.executing &&
        !plugin.silentApkUploading &&
        plugin.securityError == null

    var pendingConfirm by remember { mutableStateOf<PendingCommandConfirm?>(null) }
    var showPkgDialog by remember { mutableStateOf(false) }
    var showDpiDialog by remember { mutableStateOf(false) }
    var showPermDialog by remember { mutableStateOf(false) }
    var showGestureDialog by remember { mutableStateOf(false) }
    var showBgSuppressDialog by remember { mutableStateOf(false) }

    val silentApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onAction(AppUiAction.SilentInstallWatchApk(uri = uri, downgrade = true, grantAll = false))
        }
    }

    fun dispatch(command: WatchPluginCommand, args: String = "") {
        onAction(AppUiAction.RunWatchPluginCommand(command, args))
    }

    fun askConfirm(
        title: String,
        summary: String,
        confirmText: String,
        command: WatchPluginCommand,
        args: String = "",
    ) {
        pendingConfirm = PendingCommandConfirm(
            title = title,
            summary = summary,
            confirmText = confirmText,
            command = command,
            args = args,
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.CardGap),
    ) {
        // =====================================================================
        // Accordion 1: Health monitoring & lab unlocks (SHM + Watch SHealth Labs + Apnea)
        // =====================================================================
        CollapsibleSectionCard(
            title = "Health Monitoring and Lab Unlocking",
            subtitle = "ECG, blood pressure, sleep apnea and health lab",
            icon = WearBridgeIcons.HeartPulse,
            iconTint = colors.primary,
            iconContainer = colors.primaryContainer,
            initiallyExpanded = false,
        ) {
            ToolkitSubBlock(
                title = "Samsung Health Monitor (SHM)",
            ) {
                ToolkitCommandChip(
                    text = "SHM status",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.SHM_TOOLKIT, argsObj("action" to "status")) },
                )
                ToolkitCommandChip(
                    text = "SHM Family Bucket Unlocked",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlock the full set of SHM features with one click?",
                            summary = "Unlock sleep apnea, IHRN, BP/ECG and age restrictions at the same time, and grant required sensor permissions.",
                            confirmText = "Full set unlocked",
                            command = WatchPluginCommand.SHM_TOOLKIT,
                            args = argsObj("action" to "unlock_all"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Unlock sleep apnea",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlock sleep apnea?",
                            summary = "Writes VERSION_1_AND_2 on the watch with the native SHM key and grants blood oxygen/sensor permissions.",
                            confirmText = "Start unlocking",
                            command = WatchPluginCommand.UNLOCK_SLEEP_APNEA,
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Unlock IHRN Heart Rhythm",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlocking IHRN Irregular Heart Rhythm?",
                            summary = "Write the watch-side IHRN enable flag and grant background sensor permissions.",
                            confirmText = "Unlock IHRN",
                            command = WatchPluginCommand.SHM_TOOLKIT,
                            args = argsObj("action" to "unlock_ihrn"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Unlock BP/ECG",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlock BP/ECG on watch?",
                            summary = "Write the blood pressure and electrocardiogram service availability and terms tags on the watch side, and grant sensor permissions.",
                            confirmText = "Start unlocking",
                            command = WatchPluginCommand.SHM_TOOLKIT,
                            args = argsObj("action" to "unlock_bp_ecg"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Blood pressure calibration renewal",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Renewal blood pressure 28 day calibration?",
                            summary = "Refresh the last blood pressure calibration timestamp on the watch to the current time (the first blood pressure monitor calibration must have been completed).",
                            confirmText = "Renew now",
                            command = WatchPluginCommand.SHM_TOOLKIT,
                            args = argsObj("action" to "renew_bp_cal"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Lifting 22-year-old restriction",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Lift the 22-year-old restriction on the watch?",
                            summary = "The valid birth year will be written in the watch SHM file and age verification will be released.",
                            confirmText = "Lift restrictions",
                            command = WatchPluginCommand.SHM_TOOLKIT,
                            args = argsObj("action" to "bypass_age"),
                        )
                    },
                )
            }

            CardDivider()

            ToolkitSubBlock(
                title = "Samsung Health Lab on Watch",
                subtitle = "Antioxidant · vascular load · sleep skin temperature",
            ) {
                ToolkitCommandChip(
                    text = "Check configuration",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.SHEALTH_LABS, argsObj("action" to "status")) },
                )
                ToolkitCommandChip(
                    text = "Unlock lab features",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlock watch Samsung Health Lab?",
                            summary = "The original configuration will be backed up and switches for antioxidant index, vascular load, and sleep/menstrual skin temperature will be turned on (hardware support is required).",
                            confirmText = "Start unlocking",
                            command = WatchPluginCommand.SHEALTH_LABS,
                            args = argsObj("action" to "unlock_labs"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Unlocked (including blood pressure trends)",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Unlocked together with blood pressure trends?",
                            summary = "Note: There is mutually exclusive logic between \"Blood Pressure Trend\" and \"Vascular Load\" in Samsung Health, please select according to your needs.",
                            confirmText = "Continue to unlock",
                            command = WatchPluginCommand.SHEALTH_LABS,
                            args = argsObj("action" to "unlock_labs", "includeBpTrend" to true),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore default configuration",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.SHEALTH_LABS, argsObj("action" to "restore_labs")) },
                )
            }
        }

        // =====================================================================
        // Accordion 2: System protection & app management (OTA + Native Apps + Data Layer APK/Pkg)
        // =====================================================================
        CollapsibleSectionCard(
            title = "System protection and application management",
            subtitle = "OTA update protection, preinstalled app management and silent install",
            icon = WearBridgeIcons.PackageInstall,
            iconTint = colors.primary,
            iconContainer = colors.primaryContainer,
            initiallyExpanded = false,
        ) {
            ToolkitSubBlock(
                title = "OTA update protection",
            ) {
                ToolkitCommandChip(
                    text = "check status",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.FOTA_GUARD, argsObj("action" to "status")) },
                )
                ToolkitCommandChip(
                    text = "Freeze OTA with one click",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Freeze watch OTA system update?",
                            summary = "The wssyncmldm, SOAgent and wizard FOTA components will be frozen and remain in effect after restarting, and can be restored at any time with one click.",
                            confirmText = "Freeze now",
                            command = WatchPluginCommand.FOTA_GUARD,
                            args = argsObj("action" to "freeze"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore OTA",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.FOTA_GUARD, argsObj("action" to "restore")) },
                )
            }

            CardDivider()

            ToolkitSubBlock(
                title = "Native hidden app unlocking",
            ) {
                ToolkitCommandChip(
                    text = "check status",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.NATIVE_APPS, argsObj("action" to "status")) },
                )
                ToolkitCommandChip(
                    text = "Enable them all with one click",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.NATIVE_APPS, argsObj("action" to "enable_all")) },
                )
                ToolkitCommandChip(
                    text = "Camera controller only",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.NATIVE_APPS,
                            argsObj("action" to "enable", "pkg" to "com.samsung.android.watch.cameracontroller"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Portrait dial only",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.NATIVE_APPS,
                            argsObj("action" to "enable", "pkg" to "com.samsung.android.watch.watchface.portrait"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Only life assistant",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.NATIVE_APPS,
                            argsObj("action" to "enable", "pkg" to "com.samsung.android.app.sreminder"),
                        )
                    },
                )
            }

            CardDivider()

            ToolkitSubBlock(
                title = "Data Layer silent install & debloat",
                subtitle = "Supports downgrade-overwrite (independent of Samsung plug-in)",
            ) {
                ToolkitCommandChip(
                    text = if (plugin.silentApkUploading) {
                        val pct = plugin.silentApkUploadProgress?.let { "${(it * 100).toInt()}%" } ?: "…"
                        "In transit $pct"
                    } else {
                        "Select APK to install silently"
                    },
                    enabled = canSend,
                    onClick = { silentApkPicker.launch(silentApkMimeTypes) },
                )
                ToolkitCommandChip(
                    text = "application list",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to "list")) },
                )
                ToolkitCommandChip(
                    text = "One-click security and streamlining",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Executing Security Streamlining?",
                            summary = "Freeze diagnostic telemetry (DiagMon/DQAgent), self-test tools and Bixby voice wake-up to save battery and resume at any time with one click.",
                            confirmText = "Start streamlining",
                            command = WatchPluginCommand.PACKAGE_MANAGE,
                            args = argsObj("action" to "debloat_safe"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore streamlined items",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to "restore_safe")) },
                )
                ToolkitCommandChip(
                    text = "Manage specified package name",
                    enabled = canSend,
                    onClick = { showPkgDialog = true },
                )
            }
        }

        // =====================================================================
        // Accordion 3: Power saving & background suppression (Power Optimize)
        // =====================================================================
        CollapsibleSectionCard(
            title = "Power optimization & background control",
            subtitle = "Power diagnosis, deep sleep tuning and background wake restrictions",
            icon = WearBridgeIcons.BatteryBolt,
            iconTint = colors.primary,
            iconContainer = colors.primaryContainer,
            initiallyExpanded = false,
        ) {
            ToolkitSubBlock(
                title = "Battery checkup & one-tap power saving",
                subtitle = "Auto-exempt health and sensor components",
            ) {
                ToolkitCommandChip(
                    text = "Battery checkup",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.POWER_OPTIMIZE, argsObj("action" to "audit")) },
                )
                ToolkitCommandChip(
                    text = "One-tap painless power saving",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Run one-tap painless power saving?",
                            summary = "Turns off Wi-Fi/BLE always-on scanning and location-based auto time zone, enables the 15-second cached process freezer, freezes L1 telemetry/profiling and gently suppresses redundant cross-device background apps (persists across reboots; restore anytime).",
                            confirmText = "Apply now",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "apply_safe"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Deep power saving + Doze",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Run deep power saving and Doze tuning?",
                            summary = "Builds on painless power saving: extends the overnight Deep Doze maintenance interval from 28 minutes to 1-3 hours (health and sensor monitoring apps are exempt), freezes the Bixby voice suite and trims the non-core system allowlist; restore in one tap anytime.",
                            confirmText = "Deep optimize",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "apply_deep", "includeBixby" to true),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Tune Doze/freezer only",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.POWER_OPTIMIZE,
                            argsObj("action" to "tune_doze", "mode" to "optimize"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore Doze/scanning",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.POWER_OPTIMIZE,
                            argsObj("action" to "tune_doze", "mode" to "reset"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore everything",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Revert all power saving and background changes?",
                            summary = "Restores all tiered debloat packages, lifts presets and app background restrictions, and resets Doze parameters, radio scanning and the system allowlist.",
                            confirmText = "Restore all",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "restore_all"),
                        )
                    },
                )
            }

            CardDivider()

            ToolkitSubBlock(
                title = "Background suppression & tiered debloat",
            ) {
                ToolkitCommandChip(
                    text = "Suppress third-party background apps",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Suppress background activity of non-core apps in bulk?",
                            summary = "Sets non-core third-party apps to the restricted standby bucket and blocks background wake-ups and WakeLocks; automatically skips Samsung Health, SHM, Health Services, fall detection, every app declaring vital/health sensor permissions, plus alarms/payment/WearBridge.",
                            confirmText = "Start suppression",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "suppress_third_party"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Suppress / release specific package",
                    enabled = canSend,
                    onClick = { showBgSuppressDialog = true },
                )
                ToolkitCommandChip(
                    text = "Freeze L1 telemetry & ads",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Freeze L1 telemetry and ad components?",
                            summary = "Freezes DiagMon, DQAgent, SelfDiagnostics, Runestone behavior profiling and the Android ads/federated learning components.",
                            confirmText = "Freeze now",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "debloat_tier", "tier" to "l1", "mode" to "freeze"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Freeze Bixby voice",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Freeze the Bixby voice suite?",
                            summary = "Freezes Bixby, voice wake-up and the voice service, and clears the raise-to-wake assistant binding; frees about 110 MB of RAM.",
                            confirmText = "Freeze now",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "debloat_tier", "tier" to "bixby", "mode" to "freeze"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Freeze L2 cross-device",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Freeze L2 cross-device collaboration components?",
                            summary = "Freezes MCFDS, MDEC, SCloud, SmartThings, Buds controller and Glasses extensions that are mostly useless on non-Samsung phones; restore in one tap anytime.",
                            confirmText = "Freeze now",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "debloat_tier", "tier" to "l2", "mode" to "freeze"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Freeze SMT speech synthesis",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Freeze Samsung TTS (SMT)?",
                            summary = "Freeze it if you don't use watch read-aloud/speech playback; frees about 160 MB of resident memory and can be restored in one tap when needed.",
                            confirmText = "Freeze now",
                            command = WatchPluginCommand.POWER_OPTIMIZE,
                            args = argsObj("action" to "debloat_tier", "tier" to "tts", "mode" to "freeze"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore debloat packages",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.POWER_OPTIMIZE,
                            argsObj("action" to "debloat_tier", "tier" to "all", "mode" to "restore"),
                        )
                    },
                )
            }
        }

        // =====================================================================
        // Accordion 4: Mode direct control, parameter tuning & CSC spoofing (Modes + Tweaks + Diag + CSC)
        // =====================================================================
        CollapsibleSectionCard(
            title = "Mode direct control and system tuning",
            subtitle = "Mode toggles, display parameter tuning, log diagnostics and region spoofing",
            icon = WearBridgeIcons.WatchTerminal,
            iconTint = colors.primary,
            iconContainer = colors.primaryContainer,
            initiallyExpanded = false,
        ) {
            // Sub-block A: Watch Mode Direct Control with compact dual-action rows
            ToolkitStructuredBlock(
                title = "Watch mode direct control",
                headerAction = {
                    ToolkitCommandChip(
                        text = "read mode",
                        enabled = canSend,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "status")) },
                    )
                },
            ) {
                DualCommandControlRow(
                    title = "Sleep mode",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "bedtime", "value" to "on")) },
                    onDisable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "bedtime", "value" to "off")) },
                )
                DualCommandControlRow(
                    title = "Cinema mode",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "theater", "value" to "on")) },
                    onDisable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "theater", "value" to "off")) },
                )
                DualCommandControlRow(
                    title = "DND mode",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "dnd", "value" to "priority")) },
                    onDisable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "dnd", "value" to "off")) },
                )
                DualCommandControlRow(
                    title = "power saving mode",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "battery_saver", "value" to "on")) },
                    onDisable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "battery_saver", "value" to "off")) },
                )
                DualCommandControlRow(
                    title = "Water lock",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "water_lock", "value" to "on")) },
                    onDisable = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "water_lock", "value" to "off")) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Airplane mode",
                        modifier = Modifier.weight(1f),
                        style = WearBridgeTheme.typography.label.copy(fontWeight = FontWeight.Medium),
                        color = colors.inkPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ToolkitCommandChip(
                        text = "Turn on airplane mode",
                        enabled = canSend,
                        caution = true,
                        onClick = {
                            askConfirm(
                                title = "Turn on airplane mode on your watch?",
                                summary = "After turning on airplane mode, the Bluetooth and wireless connections will be immediately disconnected and need to be manually turned off and restored on the watch.",
                                confirmText = "Confirm to open",
                                command = WatchPluginCommand.MODE_CONTROL,
                                args = argsObj("action" to "airplane", "value" to "on"),
                            )
                        },
                    )
                }
            }

            CardDivider()

            // Sub-block B: System Tweaks with segmented presets + dual-action rows + custom dialogs
            ToolkitStructuredBlock(
                title = "System parameter tuning",
                headerAction = {
                    ToolkitCommandChip(
                        text = "Read parameters",
                        enabled = canSend,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "status")) },
                    )
                },
            ) {
                PresetActionRow(
                    title = "Animation scale",
                    enabled = canSend,
                    options = listOf(
                        "0x" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "0")) },
                        "0.5x" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "0.5")) },
                        "1.0x" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "1.0")) },
                    ),
                )
                PresetActionRow(
                    title = "Screen timeout",
                    enabled = canSend,
                    options = listOf(
                        "15s" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 15_000)) },
                        "2 min" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 120_000)) },
                        "5 min" to { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 300_000)) },
                    ),
                )
                DualCommandControlRow(
                    title = "Wireless ADB",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "adb", "enabled" to true)) },
                    onDisable = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "adb", "enabled" to false)) },
                )
                DualCommandControlRow(
                    title = "Wrist-off mute",
                    enabled = canSend,
                    onEnable = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "wrist", "muteOffBody" to true)) },
                    onDisable = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "wrist", "muteOffBody" to false)) },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
                    verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
                ) {
                    ToolkitCommandChip(
                        text = "Adjust DPI",
                        enabled = canSend,
                        onClick = { showDpiDialog = true },
                    )
                    ToolkitCommandChip(
                        text = "Assistant / gesture binding",
                        enabled = canSend,
                        onClick = { showGestureDialog = true },
                    )
                }
            }

            CardDivider()

            // Sub-block C: Diagnostics & Permission Grant
            ToolkitSubBlock(
                title = "Computer-free diagnostic and permission tools",
            ) {
                ToolkitCommandChip(
                    text = "System snapshot",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "snapshot")) },
                )
                ToolkitCommandChip(
                    text = "Capture Logcat (150 lines)",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "logcat", "lines" to 150)) },
                )
                ToolkitCommandChip(
                    text = "Samsung Health configuration list",
                    enabled = canSend,
                    onClick = {
                        dispatch(
                            WatchPluginCommand.DIAGNOSTICS,
                            argsObj("action" to "prefs_list", "pkg" to "com.samsung.android.wear.shealth"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Grant permissions/notify listening",
                    enabled = canSend,
                    onClick = { showPermDialog = true },
                )
            }

            CardDivider()

            // Sub-block D: Runtime CSC Spoof (Experimental)
            ToolkitSubBlock(
                title = "Runtime CSC region masquerading (experimental)",
                subtitle = "Memory only; reverts automatically after watch restart",
            ) {
                ToolkitCommandChip(
                    text = "View current CSC",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.CSC_SPOOF, argsObj("action" to "status")) },
                )
                ToolkitCommandChip(
                    text = "Singapore XSP/SG",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Runtime disguised as Singapore (XSP/SG)?",
                            summary = "Only replace the ro.csc sales code and country code in the memory and restart the watch health application. The watch will automatically recover after restarting.",
                            confirmText = "Disguise now",
                            command = WatchPluginCommand.CSC_SPOOF,
                            args = argsObj("action" to "spoof", "salesCode" to "XSP", "countryIso" to "SG"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "American version XAA/US",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Runtime disguised as American version (XAA/US)?",
                            summary = "Only replace the ro.csc sales code and country code in the memory, and it will automatically restore after restarting the watch.",
                            confirmText = "Disguise now",
                            command = WatchPluginCommand.CSC_SPOOF,
                            args = argsObj("action" to "spoof", "salesCode" to "XAA", "countryIso" to "US"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Korean version KOO/KR",
                    enabled = canSend,
                    onClick = {
                        askConfirm(
                            title = "Runtime disguised as Korean version (KOO/KR)?",
                            summary = "Only replace the ro.csc sales code and country code in the memory, and it will automatically restore after restarting the watch.",
                            confirmText = "Disguise now",
                            command = WatchPluginCommand.CSC_SPOOF,
                            args = argsObj("action" to "spoof", "salesCode" to "KOO", "countryIso" to "KR"),
                        )
                    },
                )
                ToolkitCommandChip(
                    text = "Restore factory CSC",
                    enabled = canSend,
                    onClick = { dispatch(WatchPluginCommand.CSC_SPOOF, argsObj("action" to "restore")) },
                )
            }
        }
    }

    // Confirm Dialog for sensitive actions
    val activeConfirm = pendingConfirm
    ConfirmDialog(
        show = activeConfirm != null,
        title = activeConfirm?.title.orEmpty(),
        summary = activeConfirm?.summary.orEmpty(),
        confirmText = activeConfirm?.confirmText ?: "Confirm",
        onConfirm = {
            val target = pendingConfirm
            pendingConfirm = null
            if (target != null) {
                dispatch(target.command, target.args)
            }
        },
        onDismiss = { pendingConfirm = null },
    )

    // Dialog 1: Custom Package Manager
    CustomPackageDialog(
        show = showPkgDialog,
        onDismiss = { showPkgDialog = false },
        onExecute = { action, pkg ->
            showPkgDialog = false
            dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to action, "pkg" to pkg))
        },
    )

    // Dialog 2: Custom DPI
    CustomDpiDialog(
        show = showDpiDialog,
        onDismiss = { showDpiDialog = false },
        onExecute = { value ->
            showDpiDialog = false
            dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "dpi", "value" to value))
        },
    )

    // Dialog 3: Permission & Notification Listener Grant
    CustomPermissionDialog(
        show = showPermDialog,
        onDismiss = { showPermDialog = false },
        onGrantPermission = { pkg, perm ->
            showPermDialog = false
            dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "grant_perm", "pkg" to pkg, "perm" to perm))
        },
        onEnableNotiListener = { comp ->
            showPermDialog = false
            dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "enable_noti_listener", "component" to comp))
        },
    )

    // Dialog 4: Assistant / Gesture App Binding
    CustomGestureDialog(
        show = showGestureDialog,
        onDismiss = { showGestureDialog = false },
        onSetAssistant = { comp ->
            showGestureDialog = false
            dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "assistant", "component" to comp))
        },
        onSetGestureApp = { comp ->
            showGestureDialog = false
            dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "gesture", "launchApp" to comp))
        },
    )

    // Dialog 5: Single-Package Background Suppression
    CustomBgSuppressDialog(
        show = showBgSuppressDialog,
        onDismiss = { showBgSuppressDialog = false },
        onExecute = { action, pkg ->
            showBgSuppressDialog = false
            dispatch(WatchPluginCommand.POWER_OPTIMIZE, argsObj("action" to action, "pkg" to pkg))
        },
    )
}

/**
 * Unified stateless command trigger button for all watch-plugin toolkit actions.
 *
 * Renders a crisp bordered tonal button (`colors.well` + `colors.controlBorder` + `colors.inkPrimary`)
 * with >= 48dp accessible touch height, avoiding arbitrary blue-vs-white style mixing across peer actions.
 * Set [caution] = true only for actions with immediate connectivity side-effects (e.g. Airplane Mode).
 */
@Composable
private fun ToolkitCommandChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    caution: Boolean = false,
) {
    val colors = WearBridgeTheme.colors
    val containerColor = if (caution) colors.warningContainer else colors.well
    val borderColor = if (caution) {
        colors.warning.copy(alpha = if (colors.isDark) 0.34f else 0.25f)
    } else {
        colors.controlBorder
    }
    val contentColor = if (caution) colors.onWarningContainer else colors.inkPrimary

    Box(
        modifier = modifier
            .heightIn(min = WearBridgeTokens.MinTouchTarget)
            .alpha(if (enabled) 1f else 0.42f)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(WearBridgeTokens.ChipShape)
                .background(containerColor)
                .border(WearBridgeTokens.HairlineBorder, borderColor, WearBridgeTokens.ChipShape)
                .padding(horizontal = 13.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = WearBridgeTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Stateful preset selection chip used inside custom input dialogs (`CustomDpiDialog`, `CustomPermissionDialog`).
 */
@Composable
private fun ToolkitPresetChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val containerColor = if (selected) colors.primaryContainer else colors.well
    val borderColor = if (selected) colors.primary else colors.controlBorder
    val borderWidth = if (selected) WearBridgeTokens.SelectedBorder else WearBridgeTokens.HairlineBorder
    val contentColor = if (selected) colors.onPrimaryContainer else colors.inkPrimary

    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clickable(
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(WearBridgeTokens.ChipShape)
                .background(containerColor)
                .border(borderWidth, borderColor, WearBridgeTokens.ChipShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = WearBridgeTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ToolkitSubBlock(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = type.tileTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = type.caption,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
            verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

@Composable
private fun ToolkitStructuredBlock(
    title: String,
    subtitle: String? = null,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = type.tileTitle,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = type.caption,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (headerAction != null) {
                headerAction()
            }
        }
        content()
    }
}

@Composable
private fun DualCommandControlRow(
    title: String,
    enabled: Boolean,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = type.label.copy(fontWeight = FontWeight.Medium),
            color = colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .clip(WearBridgeTokens.SegmentOuterShape)
                .background(colors.well)
                .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.SegmentOuterShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactSegmentButton(
                label = "enabled",
                enabled = enabled,
                onClick = onEnable,
            )
            CompactSegmentButton(
                label = "disabled",
                enabled = enabled,
                onClick = onDisable,
            )
        }
    }
}

@Composable
private fun PresetActionRow(
    title: String,
    enabled: Boolean,
    options: List<Pair<String, () -> Unit>>,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = type.label.copy(fontWeight = FontWeight.Medium),
            color = colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .clip(WearBridgeTokens.SegmentOuterShape)
                .background(colors.well)
                .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.SegmentOuterShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (label, action) ->
                CompactSegmentButton(
                    label = label,
                    enabled = enabled,
                    onClick = action,
                )
            }
        }
    }
}

@Composable
private fun CompactSegmentButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(WearBridgeTokens.SegmentInnerShape)
            .background(colors.card)
            .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.SegmentInnerShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = type.chip.copy(fontWeight = FontWeight.SemiBold),
            color = colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ToolkitInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = WearBridgeTokens.MinTouchTarget)
            .clip(WearBridgeTokens.ChipShape)
            .background(colors.well)
            .border(
                width = if (focused) WearBridgeTokens.SelectedBorder else WearBridgeTokens.HairlineBorder,
                color = if (focused) colors.primary else colors.controlBorder,
                shape = WearBridgeTokens.ChipShape,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = type.monoMeta,
                    color = colors.inkTertiary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = type.monoMeta.copy(color = colors.inkPrimary),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state -> focused = state.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(WearBridgeTokens.PillShape)
                    .background(colors.wellPressed)
                    .clickable(
                        role = Role.Button,
                        onClick = { onValueChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "Clear input",
                    modifier = Modifier.size(14.dp),
                    tint = colors.inkSecondary,
                )
            }
        }
    }
}

@Composable
private fun CustomPackageDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onExecute: (action: String, pkg: String) -> Unit,
) {
    var pkg by remember(show) { mutableStateOf("") }
    val valid = pkg.trim().contains('.')
    WindowDialog(
        show = show,
        title = "Manage watch-specific applications",
        summary = "Enter the full package name to freeze, enable or uninstall (core system components are protected and blocked).",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolkitInputField(
                value = pkg,
                onValueChange = { pkg = it },
                placeholder = "For example com.samsung.android.bixby.agent",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "Freeze",
                    enabled = valid,
                    onClick = { onExecute("disable", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "enable",
                    enabled = valid,
                    onClick = { onExecute("enable", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "Uninstall",
                    enabled = valid,
                    onClick = { onExecute("uninstall", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
            TextButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CustomDpiDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onExecute: (value: String) -> Unit,
) {
    var dpi by remember(show) { mutableStateOf("320") }
    WindowDialog(
        show = show,
        title = "Adjust watch display density (DPI)",
        summary = "The smaller the value, the more content per screen. The allowed range is 240 ~ 440, and the default can be restored at any time.",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolkitInputField(
                value = dpi,
                onValueChange = { dpi = it.filter(Char::isDigit).take(3) },
                placeholder = "240 ~ 440, such as 300 / 320 / 340",
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("280", "300", "320", "340").forEach { preset ->
                    ToolkitPresetChip(
                        text = preset,
                        selected = dpi == preset,
                        onClick = { dpi = preset },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "Restore default",
                    onClick = { onExecute("reset") },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "Apply DPI",
                    enabled = (dpi.toIntOrNull() ?: 0) in 240..440,
                    onClick = { onExecute(dpi) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun CustomPermissionDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onGrantPermission: (pkg: String, perm: String) -> Unit,
    onEnableNotiListener: (component: String) -> Unit,
) {
    var pkg by remember(show) { mutableStateOf("") }
    var perm by remember(show) { mutableStateOf("android.permission.WRITE_SECURE_SETTINGS") }

    WindowDialog(
        show = show,
        title = "Watch application authorization and notification monitoring",
        summary = "Fill in the package name and permission name to grant directly; if the package name field is filled in with the package name/service class name, you can click to enable notification monitoring.",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolkitInputField(
                value = pkg,
                onValueChange = { pkg = it },
                placeholder = "Package name (or package name/Service class name)",
            )
            ToolkitInputField(
                value = perm,
                onValueChange = { perm = it },
                placeholder = "Permission name, such as android.permission.WRITE_SECURE_SETTINGS",
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WearBridgeTokens.ChipSpacing),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "WRITE_SECURE_SETTINGS" to "android.permission.WRITE_SECURE_SETTINGS",
                    "background sensor" to "android.permission.BODY_SENSORS_BACKGROUND",
                    "floating window" to "android.permission.SYSTEM_ALERT_WINDOW",
                    "Modify system settings" to "android.permission.WRITE_SETTINGS",
                ).forEach { (label, fullPerm) ->
                    ToolkitPresetChip(
                        text = label,
                        selected = perm == fullPerm,
                        onClick = { perm = fullPerm },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "notification listening",
                    enabled = pkg.trim().contains('/'),
                    onClick = { onEnableNotiListener(pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "grant permissions",
                    enabled = pkg.trim().contains('.') && !pkg.trim().contains('/') && perm.trim().length >= 4,
                    onClick = { onGrantPermission(pkg.trim(), perm.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
            TextButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CustomGestureDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onSetAssistant: (component: String) -> Unit,
    onSetGestureApp: (component: String) -> Unit,
) {
    var component by remember(show) { mutableStateOf("") }
    WindowDialog(
        show = show,
        title = "Customized wrist-raising assistant and gesture activation",
        summary = "Enter the target application package name or component name (leave it blank and submit to clear the current binding).",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolkitInputField(
                value = component,
                onValueChange = { component = it },
                placeholder = "For example com.eg.android.AlipayGphone or leave blank to clear",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "Wrist-raise assistant",
                    onClick = { onSetAssistant(component.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "Gesture launch",
                    onClick = { onSetGestureApp(component.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
            TextButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CustomBgSuppressDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onExecute: (action: String, pkg: String) -> Unit,
) {
    var pkg by remember(show) { mutableStateOf("") }
    val valid = pkg.trim().contains('.')
    WindowDialog(
        show = show,
        title = "Watch app background suppression / release",
        summary = "Suppressing sets the app to the restricted bucket and blocks background running and WakeLocks (opening it manually in the foreground is unaffected; core system and health sensor monitoring apps are blocked automatically).",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolkitInputField(
                value = pkg,
                onValueChange = { pkg = it },
                placeholder = "e.g. com.tencent.watchwechat",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "Suppress background",
                    enabled = valid,
                    onClick = { onExecute("suppress_bg", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "Remove restriction",
                    enabled = valid,
                    onClick = { onExecute("release_bg", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
            TextButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun argsObj(vararg pairs: Pair<String, Any>): String {
    return buildString(128) {
        append('{')
        pairs.forEachIndexed { idx, (key, value) ->
            PureJson.appendKey(this, key, first = idx == 0)
            when (value) {
                is Boolean -> append(value)
                is Number -> append(value)
                else -> PureJson.appendString(this, value.toString())
            }
        }
        append('}')
    }
}
