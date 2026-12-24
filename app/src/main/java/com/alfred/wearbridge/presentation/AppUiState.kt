package com.alfred.wearbridge.presentation

import com.alfred.wearbridge.core.apk.StagedWatchApk
import com.alfred.wearbridge.core.apk.WatchApkPushStage
import com.alfred.wearbridge.core.apk.WatchApkTransferMode
import com.alfred.wearbridge.core.apk.WatchApkTransport
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.config.ThemeMode
import com.alfred.wearbridge.core.health.HealthCategory
import com.alfred.wearbridge.core.platform.CapabilityAvailability
import com.alfred.wearbridge.core.platform.CapabilityId
import com.alfred.wearbridge.core.platform.DeviceCapabilities
import com.alfred.wearbridge.core.platform.EffectiveConfig
import com.alfred.wearbridge.core.telemetry.WatchTelemetryState
import com.alfred.wearbridge.core.watchlink.WatchPluginUiState
import com.alfred.wearbridge.data.compat.AppAdaptationUiState
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.data.environment.CheckItem
import com.alfred.wearbridge.data.environment.CheckReport
import com.alfred.wearbridge.data.health.HealthBridgeState
import com.alfred.wearbridge.data.keepalive.KeepAliveState
import com.alfred.wearbridge.data.platform.RomPowerAdapter
import com.alfred.wearbridge.data.telemetry.DailySyncStat
import com.alfred.wearbridge.data.telemetry.EventRecord
import com.alfred.wearbridge.data.telemetry.SyncStatus
import com.alfred.wearbridge.data.update.UpdateChannel
import com.alfred.wearbridge.data.update.UpdateDownloadState
import com.alfred.wearbridge.data.update.UpdateInfo
import com.alfred.wearbridge.data.update.WatchPluginVersionSource

/** Environment readiness snapshot plus active refresh flag. */
data class EnvironmentState(
    val report: CheckReport = CheckReport(),
    val isChecking: Boolean = false,
)

/** Live UI state for Root-driven Wi-Fi password sync to Galaxy Watch. */
data class WifiSyncUiState(
    val isSyncing: Boolean = false,
    val lastResultText: String? = null,
    val lastSyncedCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val lastSuccess: Boolean? = null,
)

/** Live UI state for pushing a local `.apk` file to Galaxy Watch via the hooked watch plugin. */
data class WatchApkInstallUiState(
    val transferMode: WatchApkTransferMode = WatchApkTransferMode.AUTO,
    val stagedApk: StagedWatchApk? = null,
    val isStaging: Boolean = false,
    val stage: WatchApkPushStage = WatchApkPushStage.IDLE,
    val lastResultText: String? = null,
    val lastTransport: WatchApkTransport = WatchApkTransport.UNKNOWN,
    val lastAtMs: Long = 0L,
    val lastSuccess: Boolean? = null,
) {
    val isBusy: Boolean
        get() = isStaging || stage == WatchApkPushStage.SENDING
}

/** Grouping of the 21 bridged Samsung Health -> Mi Health data categories. */
enum class HealthCategoryGroup(val title: String) {
    CORE_VITALS("Core signs"),
    WORKOUT_GPS("Movement and Trajectory"),
    BODY_AND_BP("Body composition and blood pressure"),
    RECOVERY_AND_TEMP("Body temperature and recovery"),
    SLEEP_AND_ALERTS("Sleep and alarm"),
}

/** Display metadata and live queue record count for a single bridged health category. */
data class HealthCategoryItem(
    val category: HealthCategory,
    val label: String,
    val group: HealthCategoryGroup,
    val queuedCount: Int = 0,
) {
    val key: String
        get() = category.key
}

/** Ordered catalog of all 21 bridged Samsung Health -> Mi Health categories. */
val BridgedHealthCategoryCatalog: List<HealthCategoryItem> = listOf(
    HealthCategoryItem(HealthCategory.HR, "heart rate", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.SPO2, "blood oxygen", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.STRESS, "pressure", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.STEPS, "number of steps", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.CALORIES, "heat", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.FLOORS, "Climb stairs", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.VALID_STAND, "stand", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.ACTIVE_STAGES, "activity stage", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.MH_INTENSITY, "medium to high intensity", HealthCategoryGroup.CORE_VITALS),
    HealthCategoryItem(HealthCategory.WORKOUT, "Sports Reports & GPS", HealthCategoryGroup.WORKOUT_GPS),
    HealthCategoryItem(HealthCategory.WEIGHT, "Weight & BIA", HealthCategoryGroup.BODY_AND_BP),
    HealthCategoryItem(HealthCategory.BLOOD_PRESSURE, "blood pressure", HealthCategoryGroup.BODY_AND_BP),
    HealthCategoryItem(HealthCategory.SKIN_TEMP, "skin temperature", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.TEMP_TREND, "Body temperature trend", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.REST_HR, "resting heart rate", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.TRAINING_LOAD, "training load", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.VO2_MAX, "VO2 Max", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.ENERGY_SCORE, "energy score", HealthCategoryGroup.RECOVERY_AND_TEMP),
    HealthCategoryItem(HealthCategory.SLEEP, "night sleep", HealthCategoryGroup.SLEEP_AND_ALERTS),
    HealthCategoryItem(HealthCategory.DAYTIME_SLEEP, "Sporadic naps", HealthCategoryGroup.SLEEP_AND_ALERTS),
    HealthCategoryItem(HealthCategory.ABNORMAL_ALERT, "Abnormal alarm", HealthCategoryGroup.SLEEP_AND_ALERTS),
)

/** Live download / verification / watch-push lifecycle for the DirtyFrag watch plugin APK. */
sealed interface WatchPluginInstallPhase {
    data object Idle : WatchPluginInstallPhase

    data class Downloading(
        val tag: String,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val bytesPerSecond: Long = 0L,
    ) : WatchPluginInstallPhase {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }

        val percent: Int?
            get() = progress?.let { (it * 100f).toInt().coerceIn(0, 100) }
    }

    data class Verifying(val tag: String) : WatchPluginInstallPhase

    data class ReadyToPush(
        val tag: String,
        val filePath: String,
        val fileSizeBytes: Long,
    ) : WatchPluginInstallPhase

    data class Pushing(
        val tag: String,
        val transport: WatchApkTransport = WatchApkTransport.UNKNOWN,
        val detail: String = "Pushing watch plug-in to watch...",
    ) : WatchPluginInstallPhase

    data class Pushed(
        val tag: String,
        val detail: String,
        val pushedAtMs: Long,
    ) : WatchPluginInstallPhase

    data class Failed(
        val tag: String,
        val message: String,
        val canRetryPushOnly: Boolean = false,
    ) : WatchPluginInstallPhase
}

/** Update check & one-tap watch installation state for `WearDirtyFrag-Release`. */
data class WatchPluginUpdateState(
    val isChecking: Boolean = false,
    val hasChecked: Boolean = false,
    val installedVersion: String? = null,
    val versionSource: WatchPluginVersionSource = WatchPluginVersionSource.UNKNOWN,
    val latestRelease: UpdateInfo? = null,
    val hasUpdate: Boolean = false,
    val usedPrereleaseFallback: Boolean = false,
    val statusMessage: String? = null,
    val installPhase: WatchPluginInstallPhase = WatchPluginInstallPhase.Idle,
) {
    val isBusy: Boolean
        get() = isChecking ||
            installPhase is WatchPluginInstallPhase.Downloading ||
            installPhase is WatchPluginInstallPhase.Verifying ||
            installPhase is WatchPluginInstallPhase.Pushing
}

/** GitHub release check status, selected update channel, download state, and banner dismissal flag. */
data class UpdateState(
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val isChecking: Boolean = false,
    val available: UpdateInfo? = null,
    val statusMessage: String? = null,
    val dismissedBanner: Boolean = false,
    val download: UpdateDownloadState = UpdateDownloadState.Idle,
)

/** Failed Root or health operation details shown in the global failure dialog. */
data class TaskFailure(
    val title: String,
    val output: String,
)

/** Filter chips for the event timeline on the Dashboard screen. */
enum class EventFilter(val label: String) {
    ALL("All"),
    WATCH_TO_PHONE("Watch → Mobile phone"),
    PHONE_TO_WATCH("Mobile phone → watch"),
}

/**
 * Single cohesive UI state contract exposed by [MainViewModel].
 *
 * UI screens depend only on this immutable snapshot and dispatch [AppUiAction] intents.
 */
data class AppUiState(
    val onboarded: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val environment: EnvironmentState = EnvironmentState(),
    val config: SyncConfig = SyncConfig(),
    val syncStatus: SyncStatus = SyncStatus(),
    val weeklyTrend: List<DailySyncStat> = emptyList(),
    val events: List<EventRecord> = emptyList(),
    val healthBridge: HealthBridgeState = HealthBridgeState(),
    val keepAlive: KeepAliveState = KeepAliveState(),
    val watchTelemetry: WatchTelemetryState = WatchTelemetryState(),
    val watchPlugin: WatchPluginUiState = WatchPluginUiState(),
    val watchPluginUpdate: WatchPluginUpdateState = WatchPluginUpdateState(),
    val wifiSync: WifiSyncUiState = WifiSyncUiState(),
    val watchApkInstall: WatchApkInstallUiState = WatchApkInstallUiState(),
    val hookCompat: HookCompatUiState = HookCompatUiState(),
    val deviceCapabilities: DeviceCapabilities = DeviceCapabilities.unknown(),
    val adaptationState: AppAdaptationUiState? = null,
    val selectedAdaptationAppId: String? = null,
    val update: UpdateState = UpdateState(),
    val busyTask: String? = null,
    val failureDialog: TaskFailure? = null,
) {
    val effectiveConfig: EffectiveConfig
        get() = EffectiveConfig(raw = config, capabilities = deviceCapabilities)

    val isXiaomiRom: Boolean
        get() = deviceCapabilities.profile.isXiaomiRom

    /** Show Health Bridge on Xiaomi ROMs or when the user installed `com.mi.health` on any ROM. */
    val showHealthBridge: Boolean
        get() = isXiaomiRom || deviceCapabilities.isAvailable(CapabilityId.HEALTH_SINK_MI_HEALTH)

    /** True when the host device provides an adapted clock bridge (e.g. Xiaomi DeskClock). */
    val hasAdaptedClock: Boolean
        get() = deviceCapabilities.isAvailable(CapabilityId.CLOCK_ALARM_BRIDGE) ||
            deviceCapabilities.isAvailable(CapabilityId.CLOCK_TIMER_BRIDGE) ||
            deviceCapabilities.isAvailable(CapabilityId.CLOCK_WORLDCLOCK_BRIDGE)

    /** Show HyperOS Converged Device Center switch strictly on Xiaomi HyperOS devices. */
    val showDeviceCenterBridge: Boolean
        get() = isXiaomiRom &&
            deviceCapabilities.availabilityOf(CapabilityId.HYPEROS_DEVICE_CENTER) !=
            CapabilityAvailability.UNSUPPORTED_ROM

    /** Show Xiaomi Sound Recorder auto-import strictly on Xiaomi ROMs. */
    val showVoiceRecorderMiImport: Boolean
        get() = isXiaomiRom

    /** Show dedicated vendor autostart shortcut only on ROMs that provide one. */
    val showAutostartEntry: Boolean
        get() = RomPowerAdapter.forProfile(deviceCapabilities.profile).hasAutostartPage

    val visibleCompatIssueCount: Int
        get() = adaptationState?.issueCount
            ?: (hookCompat.totalAutoDisabledUnits + hookCompat.totalRuntimeFailedUnits)

    val isChecked: Boolean
        get() = environment.report.isChecked

    val isRootGranted: Boolean
        get() = environment.report[CheckItem.ROOT] == true

    val isModuleActive: Boolean
        get() = environment.report[CheckItem.MODULE] == true

    val canRunRoot: Boolean
        get() = isRootGranted && busyTask == null

    /** Enabled unlock switches across the full 9-item unlock suite (7 core + SHM age + SHealth advanced). */
    val enabledUnlockCount: Int
        get() = config.enabledUnlockCount +
            (if (config.unlockShmAgeGate) 1 else 0) +
            (if (config.unlockSHealthAdvanced) 1 else 0)

    /** Total unlock switches surfaced in the Ecology unlock suite (9). */
    val totalUnlockCount: Int
        get() = SyncConfig.TOTAL_UNLOCK_SWITCHES + 2

    /** All 21 bridged health categories hydrated with current queue record counts. */
    val healthCategories: List<HealthCategoryItem>
        get() = BridgedHealthCategoryCatalog.map { spec ->
            spec.copy(queuedCount = healthBridge.queueCounts[spec.key] ?: 0)
        }

    /** Total supported bridged health data categories (21). */
    val totalHealthCategoryCount: Int
        get() = BridgedHealthCategoryCatalog.size

    /** Number of health categories currently holding queued records. */
    val activeHealthCategoryCount: Int
        get() = healthBridge.queueCounts.values.count { it > 0 }

    val updateChannel: UpdateChannel
        get() = update.channel
}
