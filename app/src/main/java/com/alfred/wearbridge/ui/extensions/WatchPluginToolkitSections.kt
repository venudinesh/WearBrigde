package com.alfred.wearbridge.ui.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.health.PureJson
import com.alfred.wearbridge.core.watchlink.WatchPluginCommand
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ConfirmDialog
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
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
 * Grouped watch-side privileged toolkit sections displayed beneath the connection card on the
 * Watch Plugin detail page. Covers all 9 privileged watch capabilities plus Sleep Apnea unlock.
 */
@Composable
fun WatchPluginToolkitSections(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // =====================================================================
        // Group 1: Health monitoring and lab unlocking (#4 SHM + #5 Watch SHealth + Apnea)
        // =====================================================================
        Column {
            SectionHeader(title = "Health Monitoring and Lab Unlocking")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                ToolkitSubBlock(
                    title = "Samsung Health Monitor (SHM)",
                    subtitle = "Call the watch SHM key to rewrite the configuration, which will still take effect after restarting",
                ) {
                    ActionChip(
                        text = "Unlock sleep apnea",
                        prominent = canSend,
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = {
                            askConfirm(
                                title = "Unlock sleep apnea?",
                                summary = "VERSION_1_AND_2 will be written on the watch side and blood oxygen/background sensor permissions will be granted.",
                                confirmText = "Start unlocking",
                                command = WatchPluginCommand.UNLOCK_SLEEP_APNEA,
                            )
                        },
                    )
                    ActionChip(
                        text = "SHM status",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SHM_TOOLKIT, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Unlock IHRN Heart Rhythm",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Unlock BP/ECG",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Blood pressure calibration renewal",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Lifting 22-year-old restriction",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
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
                    ActionChip(
                        text = "SHM Family Bucket Unlocked",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                }

                CardDivider()

                ToolkitSubBlock(
                    title = "Samsung Health Lab on Watch",
                    subtitle = "Antioxidant index, vascular load, sleep skin temperature and menstrual skin temperature prediction",
                ) {
                    ActionChip(
                        text = "Check configuration",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SHEALTH_LABS, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Unlock lab features",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Unlocked (including blood pressure trends)",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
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
                    ActionChip(
                        text = "Restore default configuration",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SHEALTH_LABS, argsObj("action" to "restore_labs")) },
                    )
                }
            }
        }

        // =====================================================================
        // Group 2: System protection and application management (#1 FOTA + #2 Native Apps + #3 APK/Pkg)
        // =====================================================================
        Column {
            SectionHeader(title = "System protection and application management")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                ToolkitSubBlock(
                    title = "OTA update protection",
                    subtitle = "Freeze system update components to prevent patches from blocking the watch’s ability to escalate privileges",
                ) {
                    ActionChip(
                        text = "check status",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.FOTA_GUARD, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Freeze OTA with one click",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Restore OTA",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.FOTA_GUARD, argsObj("action" to "restore")) },
                    )
                }

                CardDivider()

                ToolkitSubBlock(
                    title = "Native hidden app unlocking",
                    subtitle = "Enable camera controller, portrait dial and Samsung Life Assistant that are disabled by the system",
                ) {
                    ActionChip(
                        text = "check status",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.NATIVE_APPS, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Enable them all with one click",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.NATIVE_APPS, argsObj("action" to "enable_all")) },
                    )
                    ActionChip(
                        text = "Camera controller only",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.NATIVE_APPS,
                                argsObj("action" to "enable", "pkg" to "com.samsung.android.watch.cameracontroller"),
                            )
                        },
                    )
                    ActionChip(
                        text = "Portrait dial only",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.NATIVE_APPS,
                                argsObj("action" to "enable", "pkg" to "com.samsung.android.watch.watchface.portrait"),
                            )
                        },
                    )
                    ActionChip(
                        text = "Only life assistant",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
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
                    title = "Click-free silent APK installation and app streamlining",
                    subtitle = "Supports direct override downgrade installation, telemetry simplification and custom package name management",
                ) {
                    ActionChip(
                        text = if (plugin.silentApkUploading) {
                            val pct = plugin.silentApkUploadProgress?.let { "${(it * 100).toInt()}%" } ?: "…"
                            "In transit $pct"
                        } else {
                            "Select APK to install silently"
                        },
                        prominent = canSend,
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { silentApkPicker.launch(silentApkMimeTypes) },
                    )
                    ActionChip(
                        text = "application list",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to "list")) },
                    )
                    ActionChip(
                        text = "One-click security and streamlining",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "Restore streamlined items",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to "restore_safe")) },
                    )
                    ActionChip(
                        text = "Manage specified package name",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { showPkgDialog = true },
                    )
                }
            }
        }

        // =====================================================================
        // Group 3: 省电与后台压制 (#10 Power Optimize)
        // =====================================================================
        Column {
            SectionHeader(title = "省电与后台压制")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                ToolkitSubBlock(
                    title = "耗电体检与一键省电",
                    subtitle = "检测内存/唤醒大户，调优 Doze 与进程冻结器；所有健康与传感器监测组件自动豁免不处理",
                ) {
                    ActionChip(
                        text = "耗电体检",
                        prominent = canSend,
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.POWER_OPTIMIZE, argsObj("action" to "audit")) },
                    )
                    ActionChip(
                        text = "一键无痛省电",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = {
                            askConfirm(
                                title = "执行一键无痛省电？",
                                summary = "关闭 Wi-Fi/BLE 常驻扫描与位置自动时区，启用 15 秒缓存进程冻结器，冻结 L1 遥测/画像并温和压制冗余跨设备后台（重启保留，可随时还原）。",
                                confirmText = "立即生效",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "apply_safe"),
                            )
                        },
                    )
                    ActionChip(
                        text = "深度省电 + Doze",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = {
                            askConfirm(
                                title = "执行深度省电与 Doze 调优？",
                                summary = "在无痛省电基础上：将夜间 Deep Doze 维护间隔从 28 分钟拉长至 1~3 小时（健康与传感器监测应用自动豁免），冻结 Bixby 语音套件并精简非核心系统白名单，可随时一键还原。",
                                confirmText = "深度优化",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "apply_deep", "includeBixby" to true),
                            )
                        },
                    )
                    ActionChip(
                        text = "仅调优 Doze/冻结器",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.POWER_OPTIMIZE,
                                argsObj("action" to "tune_doze", "mode" to "optimize"),
                            )
                        },
                    )
                    ActionChip(
                        text = "还原 Doze/扫描",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.POWER_OPTIMIZE,
                                argsObj("action" to "tune_doze", "mode" to "reset"),
                            )
                        },
                    )
                    ActionChip(
                        text = "一键全部还原",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            askConfirm(
                                title = "还原全部省电与后台改动？",
                                summary = "将恢复所有分级精简包、解除预设与应用后台限制，并重置 Doze 参数、射频扫描与系统白名单。",
                                confirmText = "全部还原",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "restore_all"),
                            )
                        },
                    )
                }

                CardDivider()

                ToolkitSubBlock(
                    title = "后台压制与分级精简",
                    subtitle = "通过 Standby Bucket + AppOps 限制后台与 WakeLock，含健康/体征传感器权限的应用自动跳过保护",
                ) {
                    ActionChip(
                        text = "压制第三方后台",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = {
                            askConfirm(
                                title = "批量压制非核心应用后台？",
                                summary = "将非核心第三方应用的待机分桶设为 restricted 并禁止后台唤醒与 WakeLock；自动跳过三星健康、SHM、Health Services、跌倒检测、所有声明体征/健康传感器权限的应用及闹钟/支付/WearBridge。",
                                confirmText = "开始压制",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "suppress_third_party"),
                            )
                        },
                    )
                    ActionChip(
                        text = "指定包压制 / 解除",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { showBgSuppressDialog = true },
                    )
                    ActionChip(
                        text = "冻 L1 遥测广告",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            askConfirm(
                                title = "冻结 L1 遥测与广告组件？",
                                summary = "冻结 DiagMon、DQAgent、SelfDiagnostics、Runestone 行为画像及 Android 广告/联邦学习组件。",
                                confirmText = "立即冻结",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "debloat_tier", "tier" to "l1", "mode" to "freeze"),
                            )
                        },
                    )
                    ActionChip(
                        text = "冻 Bixby 语音",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            askConfirm(
                                title = "冻结 Bixby 语音套件？",
                                summary = "冻结 Bixby 主体、语音唤醒与智能语音服务并清除抬腕助手绑定，释放约 110 MB 内存。",
                                confirmText = "立即冻结",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "debloat_tier", "tier" to "bixby", "mode" to "freeze"),
                            )
                        },
                    )
                    ActionChip(
                        text = "冻 L2 跨设备协同",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            askConfirm(
                                title = "冻结 L2 跨设备协同组件？",
                                summary = "冻结非三星手机基本无用的 MCFDS、MDEC、SCloud、SmartThings、Buds 控制器与眼镜扩展，可随时一键恢复。",
                                confirmText = "立即冻结",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "debloat_tier", "tier" to "l2", "mode" to "freeze"),
                            )
                        },
                    )
                    ActionChip(
                        text = "冻 SMT 语音合成",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            askConfirm(
                                title = "冻结三星语音合成 (SMT)？",
                                summary = "不使用手表朗读/语音播报时可冻结，可释放约 160 MB 常驻内存；需要时可一键恢复。",
                                confirmText = "立即冻结",
                                command = WatchPluginCommand.POWER_OPTIMIZE,
                                args = argsObj("action" to "debloat_tier", "tier" to "tts", "mode" to "freeze"),
                            )
                        },
                    )
                    ActionChip(
                        text = "恢复精简包",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.POWER_OPTIMIZE,
                                argsObj("action" to "debloat_tier", "tier" to "all", "mode" to "restore"),
                            )
                        },
                    )
                }
            }
        }

        // =====================================================================
        // Group 3: 手表模式直控与参数调优 (#7 Mode Control + #6 System Tweaks)
        // =====================================================================
        Column {
            SectionHeader(title = "Mode direct control and system tuning")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                ToolkitSubBlock(
                    title = "Watch mode direct control",
                    subtitle = "Read and write the watch system mode directly, without relying on the mobile phone plug-in protocol",
                ) {
                    ActionChip(
                        text = "read mode",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "sleep on",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "bedtime", "value" to "on")) },
                    )
                    ActionChip(
                        text = "sleep off",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "bedtime", "value" to "off")) },
                    )
                    ActionChip(
                        text = "Cinema open",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "theater", "value" to "on")) },
                    )
                    ActionChip(
                        text = "cinema close",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "theater", "value" to "off")) },
                    )
                    ActionChip(
                        text = "Do Not Disturb Open",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "dnd", "value" to "priority")) },
                    )
                    ActionChip(
                        text = "Do Not Disturb",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "dnd", "value" to "off")) },
                    )
                    ActionChip(
                        text = "Power saving on",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "battery_saver", "value" to "on")) },
                    )
                    ActionChip(
                        text = "Power save off",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "battery_saver", "value" to "off")) },
                    )
                    ActionChip(
                        text = "water lock open",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "water_lock", "value" to "on")) },
                    )
                    ActionChip(
                        text = "water lock off",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.MODE_CONTROL, argsObj("action" to "water_lock", "value" to "off")) },
                    )
                    ActionChip(
                        text = "flying on",
                        enabled = canSend,
                        accentColor = colors.warning,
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

                CardDivider()

                ToolkitSubBlock(
                    title = "System parameter tuning",
                    subtitle = "Animation magnification, screen timeout, display density, wrist detection and wireless ADB",
                ) {
                    ActionChip(
                        text = "Read parameters",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Animation 0.5x",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "0.5")) },
                    )
                    ActionChip(
                        text = "animation 0x",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "0")) },
                    )
                    ActionChip(
                        text = "Animation 1.0x",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "anim", "scale" to "1.0")) },
                    )
                    ActionChip(
                        text = "息屏 15 秒",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 15_000)) },
                    )
                    ActionChip(
                        text = "息屏 2 分钟",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 120_000)) },
                    )
                    ActionChip(
                        text = "Hold screen for 5 minutes",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "timeout", "ms" to 300_000)) },
                    )
                    ActionChip(
                        text = "Wireless ADB on",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "adb", "enabled" to true)) },
                    )
                    ActionChip(
                        text = "Wireless ADB Off",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "adb", "enabled" to false)) },
                    )
                    ActionChip(
                        text = "Wrist mute on",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "wrist", "muteOffBody" to true)) },
                    )
                    ActionChip(
                        text = "Wrist-off mute off",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "wrist", "muteOffBody" to false)) },
                    )
                    ActionChip(
                        text = "Adjust DPI",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { showDpiDialog = true },
                    )
                    ActionChip(
                        text = "Assistant / gesture binding",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { showGestureDialog = true },
                    )
                }
            }
        }

        // =====================================================================
        // Group 4: Diagnostics, permissions and runtime region spoofing (#8 Diagnostics + #9 CSC Spoof)
        // =====================================================================
        Column {
            SectionHeader(title = "Diagnostics, Permissions and Territory Masquerading")
            Spacer(Modifier.height(4.dp))
            SurfaceCard {
                ToolkitSubBlock(
                    title = "Computer-free diagnostic and permission tools",
                    subtitle = "Capture watch system snapshots/logs, or directly grant applications sensitive permissions and notification monitoring",
                ) {
                    ActionChip(
                        text = "System snapshot",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "snapshot")) },
                    )
                    ActionChip(
                        text = "Grab Logcat",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.DIAGNOSTICS, argsObj("action" to "logcat", "lines" to 150)) },
                    )
                    ActionChip(
                        text = "Samsung Health configuration list",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = {
                            dispatch(
                                WatchPluginCommand.DIAGNOSTICS,
                                argsObj("action" to "prefs_list", "pkg" to "com.samsung.android.wear.shealth"),
                            )
                        },
                    )
                    ActionChip(
                        text = "Grant permissions/notify listening",
                        enabled = canSend,
                        accentColor = colors.primary,
                        onClick = { showPermDialog = true },
                    )
                }

                CardDivider()

                ToolkitSubBlock(
                    title = "Runtime CSC region masquerading (experimental)",
                    subtitle = "Only modify the memory attribute area, do not change EFS/do not touch Knox, restart the watch and automatically restore it",
                ) {
                    ActionChip(
                        text = "View current CSC",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.CSC_SPOOF, argsObj("action" to "status")) },
                    )
                    ActionChip(
                        text = "Singapore XSP/SG",
                        enabled = canSend,
                        accentColor = colors.primary,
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
                    ActionChip(
                        text = "American version XAA/US",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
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
                    ActionChip(
                        text = "Korean version KOO/KR",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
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
                    ActionChip(
                        text = "Restore factory CSC",
                        enabled = canSend,
                        accentColor = colors.inkSecondary,
                        onClick = { dispatch(WatchPluginCommand.CSC_SPOOF, argsObj("action" to "restore")) },
                    )
                }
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

    // Dialog: Custom Package Manager
    CustomPackageDialog(
        show = showPkgDialog,
        onDismiss = { showPkgDialog = false },
        onExecute = { action, pkg ->
            showPkgDialog = false
            dispatch(WatchPluginCommand.PACKAGE_MANAGE, argsObj("action" to action, "pkg" to pkg))
        },
    )

    // Dialog: Custom DPI
    CustomDpiDialog(
        show = showDpiDialog,
        onDismiss = { showDpiDialog = false },
        onExecute = { value ->
            showDpiDialog = false
            dispatch(WatchPluginCommand.SYSTEM_TWEAKS, argsObj("action" to "dpi", "value" to value))
        },
    )

    // Dialog: Permission & Notification Listener Grant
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

    // Dialog: Assistant / Gesture App Binding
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

    // Dialog: Single-Package Background Suppression
    CustomBgSuppressDialog(
        show = showBgSuppressDialog,
        onDismiss = { showBgSuppressDialog = false },
        onExecute = { action, pkg ->
            showBgSuppressDialog = false
            dispatch(WatchPluginCommand.POWER_OPTIMIZE, argsObj("action" to action, "pkg" to pkg))
        },
    )
}

@Composable
private fun ToolkitSubBlock(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = type.tileTitle,
                color = colors.inkPrimary,
            )
            Text(
                text = subtitle,
                style = type.caption,
                color = colors.inkTertiary,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(WearBridgeTokens.ChipShape)
            .background(colors.well)
            .border(WearBridgeTokens.HairlineBorder, colors.cardBorder, WearBridgeTokens.ChipShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = type.monoMeta,
                color = colors.inkTertiary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = type.monoMeta.copy(color = colors.inkPrimary),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth(),
        )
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
    val colors = WearBridgeTheme.colors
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("280", "300", "320", "340").forEach { preset ->
                    ActionChip(
                        text = preset,
                        accentColor = colors.inkSecondary,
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
    val colors = WearBridgeTheme.colors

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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "WRITE_SECURE_SETTINGS" to "android.permission.WRITE_SECURE_SETTINGS",
                    "background sensor" to "android.permission.BODY_SENSORS_BACKGROUND",
                    "floating window" to "android.permission.SYSTEM_ALERT_WINDOW",
                    "Modify system settings" to "android.permission.WRITE_SETTINGS",
                ).forEach { (label, fullPerm) ->
                    ActionChip(
                        text = label,
                        accentColor = colors.inkSecondary,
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
                    text = "Set as wrist raise assistant",
                    onClick = { onSetAssistant(component.trim()) },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "Set to gesture activation",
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
        title = "手表应用后台压制 / 解除",
        summary = "压制后台会将应用设为 restricted 分桶并禁止后台运行与 WakeLock（不影响前台手动打开，核心系统及健康传感器监测应用自动拦截）。",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolkitInputField(
                value = pkg,
                onValueChange = { pkg = it },
                placeholder = "例如 com.tencent.watchwechat",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "压制后台",
                    enabled = valid,
                    onClick = { onExecute("suppress_bg", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    text = "解除限制",
                    enabled = valid,
                    onClick = { onExecute("release_bg", pkg.trim()) },
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun argsObj(vararg pairs: Pair<String, Any>): String = buildString(128) {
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
