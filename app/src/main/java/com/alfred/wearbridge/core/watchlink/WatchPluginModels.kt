package com.alfred.wearbridge.core.watchlink

/** Commands the phone can send to the DirtyFrag watch plugin. */
enum class WatchPluginCommand(
    val wire: String,
    val title: String,
    val description: String,
) {
    UNLOCK_SLEEP_APNEA(
        wire = "UNLOCK_SLEEP_APNEA",
        title = "Unlock sleep apnea",
        description = "First detect the running environment of the watch, then unlock SHM sleep apnea monitoring on the watch and grant blood oxygen permissions.",
    ),
    FOTA_GUARD(
        wire = "FOTA_GUARD",
        title = "OTA update protection",
        description = "Freeze or restore system update components on the watch with one click to avoid security patches blocking the ability to escalate privileges",
    ),
    NATIVE_APPS(
        wire = "NATIVE_APPS",
        title = "Native hidden apps",
        description = "Enable or restore disabled camera controller, portrait watch face and Samsung Life Assistant",
    ),
    SILENT_INSTALL_APK(
        wire = "SILENT_INSTALL_APK",
        title = "Install APK silently",
        description = "Stream APKs via Data Layer and click-free silent install/override downgrade on the watch",
    ),
    PACKAGE_MANAGE(
        wire = "PACKAGE_MANAGE",
        title = "Application management and streamlining",
        description = "One-click to streamline/restore diagnostic telemetry pre-installation, or freeze, enable, or uninstall watch apps by package name",
    ),
    SHM_TOOLKIT(
        wire = "SHM_TOOLKIT",
        title = "SHM deep unlock",
        description = "Unlock IHRN irregular heart rhythm, BP/ECG readiness flag, 28-day BP calibration renewal and age restrictions via SHM KeyStore",
    ),
    SHEALTH_LABS(
        wire = "SHEALTH_LABS",
        title = "Samsung Health Lab",
        description = "Read and unlock the watch Samsung Health’s antioxidant index, vascular load, menstrual skin temperature and other laboratory switches",
    ),
    SYSTEM_TWEAKS(
        wire = "SYSTEM_TWEAKS",
        title = "System parameter tuning",
        description = "Adjust animation speed, screen pause timeout, DPI, wrist detection, wireless debugging and gesture assistant",
    ),
    MODE_CONTROL(
        wire = "MODE_CONTROL",
        title = "Watch mode direct control",
        description = "Directly read and write watch sleep mode, theater mode, do not disturb, power saving, water lock and airplane mode",
    ),
    DIAGNOSTICS(
        wire = "DIAGNOSTICS",
        title = "Diagnostics and Permissions Tools",
        description = "No computer required to capture watch snapshots/Logcat, grant sensitive permissions and notification monitoring to third-party watch applications with one click",
    ),
    CSC_SPOOF(
        wire = "CSC_SPOOF",
        title = "Runtime locale masquerading",
        description = "Only replace the ro.csc sales code and country code in place in the memory, do not change EFS, and automatically restore after restarting",
    ),
    POWER_OPTIMIZE(
        wire = "POWER_OPTIMIZE",
        title = "Power saving & background suppression",
        description = "Battery checkup, Deep Doze and freezer tuning, per-package and bulk background suppression, and tiered debloat",
    ),
    ;

    companion object {
        fun fromWire(value: String?): WatchPluginCommand? =
            entries.firstOrNull { it.wire == value }
    }
}

/** Final result returned by the watch plugin for one command. */
data class WatchPluginResult(
    val command: WatchPluginCommand?,
    val ok: Boolean,
    val title: String,
    val summary: String,
    val text: String,
    val receivedAtMs: Long,
)

/** Live UI state of the watch plugin Data Layer link. */
data class WatchPluginUiState(
    val connected: Boolean = false,
    val model: String = "",
    val sdk: Int = 0,
    val appVersion: String = "",
    val appVersionCode: Int = 0,
    val executing: Boolean = false,
    val isRefreshing: Boolean = false,
    val activeCommand: WatchPluginCommand? = null,
    val activeCommandId: String? = null,
    val statusText: String = "Waiting for the watch to open the plug-in...",
    val progressLines: List<String> = emptyList(),
    val lastResult: WatchPluginResult? = null,
    val securityError: String? = null,
    val verifiedCertFingerprint: String = "",
    val silentApkUploading: Boolean = false,
    val silentApkUploadProgress: Float? = null,
    val silentApkFileName: String = "",
)
