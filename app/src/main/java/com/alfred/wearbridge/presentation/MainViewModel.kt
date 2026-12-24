package com.alfred.wearbridge.presentation

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alfred.wearbridge.BuildConfig
import com.alfred.wearbridge.WearBridgeApp
import com.alfred.wearbridge.core.ModuleStatus
import com.alfred.wearbridge.core.apk.StagedWatchApk
import com.alfred.wearbridge.core.apk.WatchApkPushStage
import com.alfred.wearbridge.core.apk.WatchApkPushStatus
import com.alfred.wearbridge.core.apk.WatchApkTransferMode
import com.alfred.wearbridge.core.apk.WatchApkTransport
import com.alfred.wearbridge.core.camera.MediaBridgeContract
import com.alfred.wearbridge.core.compat.UnitOverride
import com.alfred.wearbridge.core.compat.WearBridgeHookCatalog
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.config.ThemeMode
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.core.ipc.BridgeEmitter
import com.alfred.wearbridge.core.platform.DeviceCapabilities
import com.alfred.wearbridge.core.telemetry.WatchTelemetryState
import com.alfred.wearbridge.core.watchlink.WatchPluginCommand
import com.alfred.wearbridge.core.watchlink.WatchPluginUiState
import com.alfred.wearbridge.data.apk.WatchApkStageResult
import com.alfred.wearbridge.data.compat.AppAdaptationUiState
import com.alfred.wearbridge.data.compat.CompatDiagnosticEnv
import com.alfred.wearbridge.data.compat.DiagnosticDumpBuilder
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.data.compat.PackageScanOutcome
import com.alfred.wearbridge.data.compat.TargetPackageLabels
import com.alfred.wearbridge.data.config.RemoteConfigPublisher
import io.github.libxposed.service.XposedService
import com.alfred.wearbridge.data.environment.CheckItem
import com.alfred.wearbridge.data.health.HealthBridgeState
import com.alfred.wearbridge.data.keepalive.KeepAliveConfig
import com.alfred.wearbridge.data.shell.ShellResult
import com.alfred.wearbridge.data.telemetry.DailySyncBucket
import com.alfred.wearbridge.data.telemetry.SyncStatsAggregator
import com.alfred.wearbridge.data.telemetry.SyncStatus
import com.alfred.wearbridge.data.update.ApkVerificationResult
import com.alfred.wearbridge.data.update.UpdateChannel
import com.alfred.wearbridge.data.update.UpdateCheckResult
import com.alfred.wearbridge.data.update.UpdateDownloadResult
import com.alfred.wearbridge.data.update.UpdateDownloadState
import com.alfred.wearbridge.data.update.UpdateDownloader
import com.alfred.wearbridge.data.update.UpdateInfo
import com.alfred.wearbridge.data.update.VersionComparator
import com.alfred.wearbridge.data.update.WatchPluginApkVerification
import com.alfred.wearbridge.data.update.WatchPluginUpdateCheckResult
import com.alfred.wearbridge.data.update.WatchPluginUpdateRepository
import com.alfred.wearbridge.data.update.WatchPluginVersionSource
import com.alfred.wearbridge.data.wifi.WifiSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unidirectional ViewModel for WearBridge.
 *
 * Exposes a single [uiState] stream, a single [effects] stream for Snackbars/Intents/Clipboard,
 * and a single [onAction] intent entry point. Contains zero `Toast` calls.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext: Application
        get() = getApplication()

    private val container = WearBridgeApp.from(app)
    private val configRepository = container.configRepository
    private val eventLogStore = container.eventLogStore
    private val syncStatusStore = container.syncStatusStore
    private val watchTelemetryStore = container.watchTelemetryStore
    private val watchTelemetryNotifier = container.watchTelemetryNotifier
    private val watchExternalPublishers = container.watchExternalPublishers
    private val wearingMuteController = container.wearingMuteController
    private val wifiSyncRepository = container.wifiSyncRepository
    private val watchApkRepository = container.watchApkRepository
    private val watchPluginRepository = container.watchPluginRepository
    private val environmentRepository = container.environmentRepository
    private val healthBridgeRepository = container.healthBridgeRepository
    private val healthSyncScheduler = container.healthSyncScheduler
    private val keepAliveRepository = container.keepAliveRepository
    private val keepAliveScheduler = container.keepAliveScheduler
    private val updateRepository = container.updateRepository.apply {
        bindPreferences(app)
    }
    private val updateDownloader = container.updateDownloader
    private val updateInstaller = container.updateInstaller
    private val watchPluginUpdateRepository = container.watchPluginUpdateRepository
    private val watchPluginUpdateDownloader = container.watchPluginUpdateDownloader
    private val systemGateway = container.systemGateway
    private val compatRepository = container.compatRepository
    private val compatScanOrchestrator = container.compatScanOrchestrator

    private val _environment = MutableStateFlow(EnvironmentState())
    private val _healthBridge = MutableStateFlow(healthBridgeRepository.cachedAutoSyncState())
    private val _keepAlive = MutableStateFlow(keepAliveRepository.cachedState())
    private val _wifiSyncing = MutableStateFlow(false)
    private val _stagedWatchApk = MutableStateFlow<StagedWatchApk?>(null)
    private val _stagingWatchApk = MutableStateFlow(false)
    private val _watchPluginUpdate = MutableStateFlow(
        watchPluginUpdateRepository.knownVersion().let { known ->
            WatchPluginUpdateState(
                installedVersion = known.version,
                versionSource = known.source,
            )
        },
    )
    private val _update = MutableStateFlow(
        UpdateState(channel = updateRepository.currentChannel()),
    )
    private val _busyTask = MutableStateFlow<String?>(null)
    private val _failureDialog = MutableStateFlow<TaskFailure?>(null)
    private val _adaptationState = MutableStateFlow<AppAdaptationUiState?>(null)
    private val _selectedAdaptationAppId = MutableStateFlow<String?>(null)
    private var adaptationEvalJob: Job? = null
    private var keepAliveRefreshJob: Job? = null
    private var watchApkTimeoutJob: Job? = null
    private var watchPluginCheckJob: Job? = null
    private var watchPluginInstallJob: Job? = null
    private var watchPluginDownloadCancelFlag: AtomicBoolean = AtomicBoolean(false)
    private var activeWatchPluginPush: ActiveWatchPluginPush? = null
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var updateDownloadCancelFlag: AtomicBoolean = AtomicBoolean(false)
    private var pendingInstallAfterPermission: Boolean = false

    private data class ActiveWatchPluginPush(
        val tag: String,
        val version: String,
        val startedAtMs: Long,
    )

    private val _effects = MutableSharedFlow<AppUiEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<AppUiEffect> = _effects.asSharedFlow()

    private data class PersistedSnapshot(
        val onboarded: Boolean,
        val themeMode: ThemeMode,
        val config: SyncConfig,
        val syncStatus: SyncStatus,
        val dailyBuckets: Map<LocalDate, DailySyncBucket>,
    )

    private data class EphemeralSnapshot(
        val environment: EnvironmentState,
        val healthBridge: HealthBridgeState,
        val update: UpdateState,
        val busyTask: String?,
        val failureDialog: TaskFailure?,
    )

    private data class CompanionSnapshot(
        val watchTelemetry: WatchTelemetryState,
        val wifiSync: WifiSyncUiState,
        val watchApkInstall: WatchApkInstallUiState,
        val hookCompat: HookCompatUiState,
        val watchPlugin: WatchPluginUiState,
        val watchPluginUpdate: WatchPluginUpdateState,
        val deviceCapabilities: DeviceCapabilities,
        val adaptationState: AppAdaptationUiState?,
        val selectedAdaptationAppId: String?,
    )

    private val persistedFlow = combine(
        configRepository.onboarded,
        configRepository.themeMode,
        configRepository.syncConfig,
        syncStatusStore.status,
        syncStatusStore.dailyBuckets,
    ) { onboarded, themeMode, config, status, buckets ->
        PersistedSnapshot(onboarded, themeMode, config, status, buckets)
    }

    private val ephemeralFlow = combine(
        _environment,
        _healthBridge,
        _update,
        _busyTask,
        _failureDialog,
    ) { environment, healthBridge, update, busyTask, failureDialog ->
        EphemeralSnapshot(environment, healthBridge, update, busyTask, failureDialog)
    }

    private val keepAliveFlow = combine(
        _keepAlive,
        keepAliveRepository.config,
    ) { keepAlive, keepAliveConfig ->
        keepAlive.copy(config = keepAliveConfig)
    }

    private val watchApkFlow = combine(
        watchApkRepository.transferMode,
        _stagedWatchApk,
        _stagingWatchApk,
        watchApkRepository.status,
    ) { mode, stagedApk, isStaging, status ->
        status.toUiState(
            transferMode = mode,
            stagedApk = stagedApk,
            isStaging = isStaging,
        )
    }

    private val wifiSyncFlow = combine(
        wifiSyncRepository.status,
        _wifiSyncing,
    ) { wifiStatus, wifiSyncing ->
        wifiStatus.toUiState(isSyncing = wifiSyncing)
    }

    private val platformAdaptationFlow = combine(
        container.deviceCapabilities,
        _adaptationState,
        _selectedAdaptationAppId,
    ) { capabilities, adaptationState, selectedAppId ->
        Triple(capabilities, adaptationState, selectedAppId)
    }

    private val watchPluginCombinedFlow = combine(
        watchPluginRepository.state,
        _watchPluginUpdate,
        platformAdaptationFlow,
    ) { plugin, pluginUpdate, platformTriple ->
        Triple(plugin, pluginUpdate, platformTriple)
    }

    private val companionFlow = combine(
        watchTelemetryStore.state,
        wifiSyncFlow,
        watchApkFlow,
        compatRepository.state,
        watchPluginCombinedFlow,
    ) { watchTelemetry, wifiSync, watchApkInstall, hookCompat, (watchPlugin, watchPluginUpdate, platformTriple) ->
        val (deviceCapabilities, adaptationState, selectedAppId) = platformTriple
        CompanionSnapshot(
            watchTelemetry = watchTelemetry,
            wifiSync = wifiSync,
            watchApkInstall = watchApkInstall,
            hookCompat = hookCompat,
            watchPlugin = watchPlugin,
            watchPluginUpdate = watchPluginUpdate,
            deviceCapabilities = deviceCapabilities,
            adaptationState = adaptationState,
            selectedAdaptationAppId = selectedAppId,
        )
    }

    val uiState: StateFlow<AppUiState> = combine(
        persistedFlow,
        ephemeralFlow,
        eventLogStore.events,
        keepAliveFlow,
        companionFlow,
    ) { persisted, ephemeral, events, keepAlive, companion ->
        AppUiState(
            onboarded = persisted.onboarded,
            themeMode = persisted.themeMode,
            environment = ephemeral.environment,
            config = persisted.config,
            syncStatus = persisted.syncStatus,
            weeklyTrend = SyncStatsAggregator.buildWeeklyTrend(persisted.dailyBuckets),
            events = events,
            healthBridge = ephemeral.healthBridge,
            keepAlive = keepAlive,
            watchTelemetry = companion.watchTelemetry,
            watchPlugin = companion.watchPlugin,
            watchPluginUpdate = companion.watchPluginUpdate,
            wifiSync = companion.wifiSync,
            watchApkInstall = companion.watchApkInstall,
            hookCompat = companion.hookCompat,
            deviceCapabilities = companion.deviceCapabilities,
            adaptationState = companion.adaptationState,
            selectedAdaptationAppId = companion.selectedAdaptationAppId,
            update = ephemeral.update,
            busyTask = ephemeral.busyTask,
            failureDialog = ephemeral.failureDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppUiState(
            onboarded = configRepository.onboarded.value,
            themeMode = configRepository.themeMode.value,
            config = configRepository.syncConfig.value,
            syncStatus = syncStatusStore.status.value,
            weeklyTrend = SyncStatsAggregator.buildWeeklyTrend(syncStatusStore.dailyBuckets.value),
            events = eventLogStore.events.value,
            healthBridge = _healthBridge.value,
            keepAlive = _keepAlive.value,
            watchTelemetry = watchTelemetryStore.state.value,
            watchPlugin = watchPluginRepository.state.value,
            watchPluginUpdate = _watchPluginUpdate.value,
            wifiSync = wifiSyncRepository.status.value.toUiState(isSyncing = false),
            watchApkInstall = watchApkRepository.status.value.toUiState(
                transferMode = watchApkRepository.currentTransferMode(),
                stagedApk = null,
                isStaging = false,
            ),
            hookCompat = compatRepository.state.value,
            deviceCapabilities = container.deviceCapabilities.value,
            adaptationState = _adaptationState.value,
            selectedAdaptationAppId = _selectedAdaptationAppId.value,
            update = _update.value,
        ),
    )

    init {
        maybeAutoCheckUpdate()
        observeWatchPluginVersion()
        observeWatchPluginPushStatus()
        observeAdaptationTriggers()
        refreshAdaptationState()
        val cachedTelemetry = watchTelemetryStore.current()
        if (cachedTelemetry.hasBatteryLevel || cachedTelemetry.updatedAtMs > 0L) {
            watchExternalPublishers.publish(
                state = cachedTelemetry,
                config = configRepository.currentSyncConfig(),
            )
        }
    }

    fun onAction(action: AppUiAction) {
        when (action) {
            AppUiAction.RefreshEnvironment -> refreshEnvironment()
            AppUiAction.CompleteOnboarding -> configRepository.setOnboarded(true)
            is AppUiAction.SetThemeMode -> configRepository.setThemeMode(action.mode)
            is AppUiAction.UpdateConfig -> updateSyncConfig(action.transform)
            is AppUiAction.FixCheckItem -> fixCheckItem(action.item)

            AppUiAction.FixAllWithRoot -> runRootAction(
                title = "One-click authorization",
                successMessage = "Granted Do Not Disturb permission and added to battery whitelist",
            ) { systemGateway.fixAllWithRoot() }

            AppUiAction.GrantDndAccess -> runRootAction(
                title = "Grant Do Not Disturb permission",
                successMessage = "Do Not Disturb permission has been granted to this app and watch plug-in",
            ) { systemGateway.grantDndAccess() }

            AppUiAction.ApplyBatteryWhitelist -> runRootAction(
                title = "Add to battery whitelist",
                successMessage = "Added to battery whitelist and allowed to run in the background",
            ) { systemGateway.applyBatteryWhitelist() }

            AppUiAction.RestartPlugin -> runRootAction(
                title = "Restart watch plug-in",
                successMessage = "The plug-in has stopped, opening Galaxy Wearable and restarting it",
                onSuccess = {
                    emitIntent("Galaxy Wearable is not installed") { ctx -> systemGateway.openWearable(ctx) }
                },
            ) { systemGateway.stopPlugin() }

            AppUiAction.OpenWatchFirmwareUpdate -> runRootAction(
                title = "Turn on firmware update",
                successMessage = "Watch firmware update page opened",
            ) { systemGateway.openWatchSoftwareUpdate() }

            AppUiAction.OpenLsposedManager -> runRootAction(
                title = "Open LSPosed Manager",
                successMessage = "LSPosed manager opened",
            ) { systemGateway.openLsposedManager() }

            AppUiAction.RepairSpayDatabase -> runRootAction(
                title = "Initialize Samsung smart card database",
                successMessage = "Already initialized, just reopen the Samsung smart card",
            ) { systemGateway.initGearDatabase() }

            AppUiAction.OpenDndSettings -> emitIntent("Unable to open system Do Not Disturb permission setting") { ctx ->
                systemGateway.openDndAccessSettings(ctx)
            }

            AppUiAction.RequestBatteryWhitelistApp -> emitIntent("Unable to open battery optimization settings") { ctx ->
                systemGateway.requestIgnoreBatteryOptimizations(ctx)
            }

            is AppUiAction.OpenBatteryConfig -> emitIntent("Unable to open app battery saving settings") { ctx ->
                systemGateway.openBatteryConfig(ctx, action.packageName, action.label)
            }

            AppUiAction.OpenAutostart -> emitIntent("Unable to open background and auto-start settings") { ctx ->
                systemGateway.openAutostart(ctx)
            }

            AppUiAction.OpenWearable -> emitIntent("Galaxy Wearable is not installed") { ctx ->
                systemGateway.openWearable(ctx)
            }

            is AppUiAction.OpenStore -> emitIntent("Can't open app store") { ctx ->
                systemGateway.openStore(ctx, action.packageName)
            }

            is AppUiAction.OpenAppInfo -> emitIntent("Unable to open app details") { ctx ->
                systemGateway.openAppDetails(ctx, action.packageName)
            }

            is AppUiAction.OpenUrl -> emitIntent("No browser available") { ctx ->
                systemGateway.openUrl(ctx, action.url)
            }

            // Watch telemetry, modes & auto-mute toggles
            is AppUiAction.ToggleWatchBatteryTelemetry -> {
                updateSyncConfig { it.copy(watchBatteryTelemetry = action.enabled) }
                if (!action.enabled) {
                    watchTelemetryNotifier.cancelChargingOngoing()
                    watchTelemetryNotifier.cancelFullChargeAlert()
                }
                watchExternalPublishers.publish(
                    state = watchTelemetryStore.current(),
                    config = configRepository.currentSyncConfig(),
                    forceBluetooth = true,
                    forceDeviceCenter = true,
                )
            }

            is AppUiAction.ToggleWatchFullChargeAlert -> {
                updateSyncConfig { it.copy(watchFullChargeAlert = action.enabled) }
                if (!action.enabled) {
                    watchTelemetryNotifier.cancelFullChargeAlert()
                }
            }

            is AppUiAction.SetWatchFullChargeThreshold -> {
                val clamped = action.threshold.coerceIn(
                    SyncConfig.MIN_WATCH_FULL_CHARGE_THRESHOLD,
                    SyncConfig.MAX_WATCH_FULL_CHARGE_THRESHOLD,
                )
                updateSyncConfig { it.copy(watchFullChargeThreshold = clamped) }
            }

            is AppUiAction.ToggleWatchDisconnectAlert -> {
                updateSyncConfig { it.copy(watchDisconnectAlert = action.enabled) }
                if (!action.enabled) {
                    watchTelemetryNotifier.cancelDisconnectAlert()
                }
            }

            is AppUiAction.ToggleWatchBluetoothBatteryBroadcast -> {
                updateSyncConfig { it.copy(watchBluetoothBatteryBroadcast = action.enabled) }
                watchExternalPublishers.publish(
                    state = watchTelemetryStore.current(),
                    config = configRepository.currentSyncConfig(),
                    forceBluetooth = true,
                )
            }

            is AppUiAction.ToggleWatchDeviceCenterBridge -> {
                updateSyncConfig { it.copy(watchDeviceCenterBridge = action.enabled) }
                watchExternalPublishers.publish(
                    state = watchTelemetryStore.current(),
                    config = configRepository.currentSyncConfig(),
                    forceDeviceCenter = true,
                )
            }

            is AppUiAction.ToggleTheaterModeSync -> {
                updateSyncConfig { it.copy(theaterModeSync = action.enabled) }
            }

            is AppUiAction.ToggleWearingAutoMute -> {
                updateSyncConfig { it.copy(wearingAutoMutePhone = action.enabled) }
                if (!action.enabled) {
                    wearingMuteController.forceRestoreIfMuted()
                }
            }

            // Root Wi-Fi password sync
            is AppUiAction.ToggleWifiConfigSync -> {
                updateSyncConfig { it.copy(wifiConfigSyncEnabled = action.enabled) }
            }

            AppUiAction.TriggerWifiSync -> runWifiSyncNow()

            // Clock, calendar & companion ecosystem tools
            is AppUiAction.ToggleTimerSync -> {
                updateSyncConfig { it.copy(timerSyncEnabled = action.enabled) }
            }

            is AppUiAction.ToggleWorldClockSync -> {
                updateSyncConfig { it.copy(worldClockSyncEnabled = action.enabled) }
            }

            is AppUiAction.ToggleCalendarEnhance -> {
                updateSyncConfig { it.copy(calendarEnhanceEnabled = action.enabled) }
            }

            is AppUiAction.ToggleVoiceRecorderEnhance -> {
                updateSyncConfig { it.copy(voiceRecorderEnhanceEnabled = action.enabled) }
            }

            is AppUiAction.ToggleVoiceRecorderMiImport -> {
                updateSyncConfig { it.copy(voiceRecorderMiImport = action.enabled) }
            }

            is AppUiAction.ToggleCameraController -> {
                updateSyncConfig { it.copy(cameraControllerEnabled = action.enabled) }
                notifyWatchCameraOobeSync()
            }

            // Watch APK install push
            is AppUiAction.SelectWatchApk -> selectWatchApk(action.uri)
            AppUiAction.ClearSelectedWatchApk -> clearSelectedWatchApk()
            is AppUiAction.SetWatchApkTransferMode -> watchApkRepository.setTransferMode(action.mode)
            AppUiAction.PushSelectedWatchApk -> pushSelectedWatchApk()

            // Extended unlock suite toggles
            is AppUiAction.ToggleUnlockShmAgeGate -> {
                updateSyncConfig { it.copy(unlockShmAgeGate = action.enabled) }
            }

            is AppUiAction.ToggleUnlockSHealthAdvanced -> {
                updateSyncConfig { it.copy(unlockSHealthAdvanced = action.enabled) }
            }

            AppUiAction.RefreshKeepAliveStatus -> refreshKeepAliveStatus()
            is AppUiAction.UpdateKeepAliveConfig -> updateKeepAliveConfig(action.transform)
            AppUiAction.ApplyKeepAliveNow -> runKeepAliveApply(trigger = "manual")
            AppUiAction.RestoreKeepAliveDefaults -> runKeepAliveRestoreDefaults()

            AppUiAction.RefreshHealthSummary -> refreshHealthSummary()
            AppUiAction.RunHealthSyncNow -> runHealthSyncNow()
            AppUiAction.RequestHealthDump -> runHealthDump()
            AppUiAction.PushToMiHealth -> runHealthPush()

            AppUiAction.RefreshAllCompatAndEnvironment -> refreshAllCompatAndEnvironment()
            is AppUiAction.InspectSupportedApp -> {
                _selectedAdaptationAppId.value = action.appId
            }
            AppUiAction.DismissSupportedAppDetail -> {
                _selectedAdaptationAppId.value = null
            }
            is AppUiAction.ScanAllCompat -> runCompatScanAll(force = action.force)
            is AppUiAction.ScanPackageCompat -> runCompatScanPackage(action.packageName, force = action.force)
            is AppUiAction.ResetUnitCircuitBreaker -> resetUnitCircuitBreaker(action.packageName, action.unitId)
            is AppUiAction.SetUnitOverride -> setUnitOverride(action.packageName, action.unitId, action.override)
            is AppUiAction.RequestLspScope -> requestLspScope(action.packageName)
            is AppUiAction.RestartTargetPackage -> restartTargetPackage(action.packageName)
            is AppUiAction.ExportCompatDiagnostics -> exportCompatDiagnostics(action.packageName)
            is AppUiAction.CopyCompatDiagnosticsSummary -> copyCompatDiagnosticsSummary(action.packageName)

            AppUiAction.SyncAlarmsNow -> {
                if (!configRepository.currentSyncConfig().alarmSync) {
                    emitMessage("Please turn on the \"Alarm Clock Sync\" switch first", isError = true)
                } else {
                    val sent = BridgeEmitter.requestAlarmSyncNow(appContext)
                    emitMessage(
                        if (sent) "A full alarm clock synchronization request has been sent to the watch plug-in" else "Failed to send alarm synchronization request",
                        isError = !sent,
                    )
                }
            }

            is AppUiAction.SimulateWatchSleep -> {
                BridgeEmitter.sendSleepState(appContext, action.sleeping)
                emitMessage(
                    if (action.sleeping) "Analog sleep signal sent (standby link)" else "Analog wake-up signal sent (standby link)",
                )
            }

            AppUiAction.RefreshWatchPlugin -> watchPluginRepository.refreshConnection()
            is AppUiAction.RunWatchPluginCommand -> {
                val error = watchPluginRepository.sendCommand(action.command, action.args)
                if (error != null) emitMessage(error, isError = true)
            }
            is AppUiAction.SilentInstallWatchApk -> {
                val error = watchPluginRepository.silentInstallApk(
                    uri = action.uri,
                    downgrade = action.downgrade,
                    grantAll = action.grantAll,
                )
                if (error != null) emitMessage(error, isError = true)
            }
            AppUiAction.ClearWatchPluginResult -> watchPluginRepository.clearLastResult()
            is AppUiAction.CheckWatchPluginUpdate -> checkWatchPluginUpdate(manual = action.manual)
            is AppUiAction.InstallWatchPluginUpdate -> installWatchPluginUpdate(
                forceRedownload = action.forceRedownload,
            )
            AppUiAction.CancelWatchPluginDownload -> cancelWatchPluginDownload()

            AppUiAction.ClearEventLogs -> {
                eventLogStore.clear()
                emitMessage("Application log cleared")
            }

            AppUiAction.ClearSyncStats -> {
                syncStatusStore.clearRecords()
                emitMessage("Sync statistics reset")
            }

            is AppUiAction.CopyText -> {
                _effects.tryEmit(AppUiEffect.CopyToClipboard(action.label, action.text))
            }

            is AppUiAction.CheckUpdate -> checkUpdate(manual = action.manual)
            is AppUiAction.SetUpdateChannel -> setUpdateChannel(action.channel)
            is AppUiAction.DownloadUpdate -> downloadUpdate(forceRedownload = action.forceRedownload)
            AppUiAction.CancelUpdateDownload -> cancelUpdateDownload()
            AppUiAction.InstallDownloadedUpdate -> installDownloadedUpdate()
            AppUiAction.DismissUpdateBanner -> _update.update { it.copy(dismissedBanner = true) }
            AppUiAction.DismissFailureDialog -> _failureDialog.value = null
        }
    }

    private fun fixCheckItem(item: CheckItem) {
        when (item) {
            CheckItem.ROOT -> refreshEnvironment()
            CheckItem.MODULE -> runRootAction(
                title = "Open LSPosed",
                successMessage = "Please enable the module and check the scope, then restart the phone",
            ) { systemGateway.openLsposedManager() }

            CheckItem.PLUGIN -> emitIntent("Can't open app store") { ctx ->
                systemGateway.openStore(ctx, PackageNames.WEARABLE)
            }

            CheckItem.DND_PLUGIN -> runRootAction(
                title = "Grant Do Not Disturb permission to the plugin",
                successMessage = "Do Not Disturb permission granted",
            ) { systemGateway.grantDndAccess() }

            CheckItem.DND_APP -> emitIntent("Unable to open system Do Not Disturb permission setting") { ctx ->
                systemGateway.openDndAccessSettings(ctx)
            }

            CheckItem.BATTERY_PLUGIN -> runRootAction(
                title = "Add to battery whitelist",
                successMessage = "Added to battery whitelist",
            ) { systemGateway.applyBatteryWhitelist() }

            CheckItem.BATTERY_APP -> emitIntent("Unable to open battery optimization settings") { ctx ->
                systemGateway.requestIgnoreBatteryOptimizations(ctx)
            }
        }
    }

    private fun updateSyncConfig(transform: (SyncConfig) -> SyncConfig) {
        configRepository.updateConfig(transform)
        RemoteConfigPublisher.pushNow()
        healthSyncScheduler.syncPeriodicSchedule(container.effectiveConfig())
    }

    private fun notifyWatchCameraOobeSync() {
        for (pkg in PackageNames.PLUGIN_PACKAGES) {
            try {
                appContext.sendBroadcast(
                    Intent(MediaBridgeContract.ACTION_CAMERA_STATE_PUSH).apply {
                        setPackage(pkg)
                        putExtra(MediaBridgeContract.EXTRA_COMMAND, MediaBridgeContract.EVT_ENABLE_WATCH_APP)
                        putExtra(MediaBridgeContract.EXTRA_TIMESTAMP, System.currentTimeMillis())
                    },
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun runWifiSyncNow() {
        if (_wifiSyncing.value) return
        if (!configRepository.currentSyncConfig().wifiConfigSyncEnabled) {
            emitMessage("Please turn on the \"Wi-Fi password synchronization\" switch first", isError = true)
            return
        }
        _wifiSyncing.value = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                wifiSyncRepository.syncSavedNetworksToWatch(force = true)
            }
            _wifiSyncing.value = false
            emitMessage(result.message, isError = !result.ok)
        }
    }

    private fun selectWatchApk(uri: Uri) {
        if (_stagingWatchApk.value || watchApkRepository.currentStatus().stage == WatchApkPushStage.SENDING) {
            return
        }
        _stagingWatchApk.value = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                watchApkRepository.stageApkFromUri(uri)
            }
            _stagingWatchApk.value = false
            when (result) {
                is WatchApkStageResult.Ready -> {
                    _stagedWatchApk.value = result.apk
                    emitMessage("Parsed installation package: ${result.apk.labelOrPackage}")
                }
                is WatchApkStageResult.Invalid -> {
                    emitMessage(result.reason, isError = true)
                }
            }
        }
    }

    private fun clearSelectedWatchApk() {
        if (_stagingWatchApk.value) return
        _stagedWatchApk.value = null
        watchApkTimeoutJob?.cancel()
        watchApkTimeoutJob = null
        viewModelScope.launch(Dispatchers.IO) {
            watchApkRepository.clearStagedCache()
        }
        if (watchApkRepository.currentStatus().stage == WatchApkPushStage.SENDING) {
            watchApkRepository.recordPluginResult(
                stage = WatchApkPushStage.IDLE,
                success = null,
                transport = WatchApkTransport.UNKNOWN,
                appName = null,
                packageName = null,
                fileName = null,
                detail = "Waiting has been cancelled, you can reselect and push",
            )
        }
    }

    private fun pushSelectedWatchApk() {
        val staged = _stagedWatchApk.value
        if (staged == null) {
            emitMessage("Please select a local .apk installation package first", isError = true)
            return
        }
        if (_stagingWatchApk.value || watchApkRepository.currentStatus().stage == WatchApkPushStage.SENDING) {
            return
        }
        val mode = watchApkRepository.currentTransferMode()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                watchApkRepository.pushStagedApk(staged = staged, mode = mode)
            }
            emitMessage(result.message, isError = !result.ok)
            if (result.ok) {
                scheduleWatchApkTimeout(staged)
            }
        }
    }

    private fun scheduleWatchApkTimeout(staged: StagedWatchApk) {
        watchApkTimeoutJob?.cancel()
        val pushId = watchApkRepository.currentPushId()
        val dispatchedAt = watchApkRepository.currentStatus().lastAtMs
        watchApkTimeoutJob = viewModelScope.launch {
            delay(WATCH_APK_ACK_TIMEOUT_MS)
            val afterAck = watchApkRepository.currentStatus()
            val samePushAfterAck = pushId == null || watchApkRepository.currentPushId() == pushId
            if (afterAck.stage == WatchApkPushStage.SENDING &&
                samePushAfterAck &&
                afterAck.lastAtMs >= dispatchedAt &&
                !watchApkRepository.hasActivePluginClaim(pushId)
            ) {
                val msg = watchApkRepository.buildAckTimeoutMessage(pushId)
                watchApkRepository.recordPluginResult(
                    stage = WatchApkPushStage.FAILED,
                    success = false,
                    transport = afterAck.lastTransport,
                    appName = staged.displayName,
                    packageName = staged.packageName,
                    fileName = staged.stagedFileName,
                    detail = msg,
                    pushId = pushId,
                )
                emitMessage(msg, isError = true)
                return@launch
            }

            delay(WATCH_APK_TIMEOUT_MS - WATCH_APK_ACK_TIMEOUT_MS)
            val current = watchApkRepository.currentStatus()
            val samePush = pushId == null || watchApkRepository.currentPushId() == pushId
            if (current.stage == WatchApkPushStage.SENDING && samePush && current.lastAtMs >= dispatchedAt) {
                val msg = "Timeout waiting for watch plug-in transmission return: Please confirm that the watch is online and nearby and try again"
                watchApkRepository.recordPluginResult(
                    stage = WatchApkPushStage.FAILED,
                    success = false,
                    transport = current.lastTransport,
                    appName = staged.displayName,
                    packageName = staged.packageName,
                    fileName = staged.stagedFileName,
                    detail = msg,
                    pushId = pushId,
                )
                emitMessage(msg, isError = true)
            }
        }
    }

    private fun refreshEnvironment() {
        syncUpdateInstallPermissionOnResume()
        if (_environment.value.isChecking) return
        _environment.update { it.copy(isChecking = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                container.refreshDeviceCapabilities()
                environmentRepository.collect()
            }
            _environment.value = EnvironmentState(report = report, isChecking = false)
            compatScanOrchestrator.refreshLspScope()
            compatScanOrchestrator.launchStaleSweep(force = false)
            refreshAdaptationState()
            if (report[CheckItem.ROOT] == true) {
                refreshKeepAliveStatus()
            } else {
                keepAliveRefreshJob?.cancel()
                keepAliveRefreshJob = null
                _keepAlive.update { it.copy(isLoading = false, hasChecked = true, targets = emptyList()) }
            }
        }
    }

    private fun refreshAllCompatAndEnvironment() {
        refreshEnvironment()
        runCompatScanAll(force = true)
    }

    private fun observeAdaptationTriggers() {
        viewModelScope.launch {
            combine(
                container.deviceCapabilities,
                container.packageMutationTick,
                compatRepository.state,
                configRepository.syncConfig,
                watchPluginRepository.state,
            ) { _, _, _, _, _ -> Unit }.collect {
                refreshAdaptationState()
            }
        }
        viewModelScope.launch {
            combine(
                _watchPluginUpdate,
                _environment,
            ) { _, _ -> Unit }.collect {
                refreshAdaptationState()
            }
        }
    }

    private fun refreshAdaptationState() {
        adaptationEvalJob?.cancel()
        adaptationEvalJob = viewModelScope.launch {
            val evaluated = withContext(Dispatchers.IO) {
                val caps = container.deviceCapabilities.value
                val watchPlugin = watchPluginRepository.state.value
                val watchUpdate = _watchPluginUpdate.value
                val watchVersion = watchPlugin.appVersion.takeIf { it.isNotBlank() }
                    ?: watchUpdate.installedVersion
                val moduleActive = _environment.value.report[CheckItem.MODULE] == true ||
                    ModuleStatus.isActive()
                compatRepository.evaluateAdaptations(
                    capabilities = caps,
                    watchPluginInstalledVersion = watchVersion,
                    watchPluginConnected = watchPlugin.connected,
                    watchPluginLatestVersion = watchUpdate.latestRelease?.version,
                    activeConfig = configRepository.currentSyncConfig(),
                    moduleActive = moduleActive,
                    watchPluginProtocolVersion = if (watchPlugin.connected) 2 else 0,
                    watchPluginCertVerified = watchPlugin.securityError == null,
                    watchPluginSecurityError = watchPlugin.securityError,
                )
            }
            _adaptationState.value = evaluated
        }
    }

    private fun refreshKeepAliveStatus() {
        keepAliveRefreshJob?.cancel()
        _keepAlive.update { it.copy(isLoading = true) }
        keepAliveRefreshJob = viewModelScope.launch {
            val next = withContext(Dispatchers.IO) { keepAliveRepository.inspectStatus() }
            _keepAlive.value = next
        }
    }

    private fun updateKeepAliveConfig(transform: (KeepAliveConfig) -> KeepAliveConfig) {
        val prev = keepAliveRepository.currentConfig()
        val next = keepAliveRepository.updateConfig(transform)
        keepAliveScheduler.syncSchedule(next)

        when {
            !prev.enabled && next.enabled -> {
                if (_environment.value.report[CheckItem.ROOT] == true) {
                    runKeepAliveApply(trigger = "enable")
                } else {
                    emitMessage("Root process keep-alive is enabled and will be automatically hardened after root permission is granted.")
                }
            }

            prev.enabled && !next.enabled -> {
                emitMessage("Root process keep-alive timing guard disabled")
            }

            prev.includeExtendedApps != next.includeExtendedApps &&
                _environment.value.report[CheckItem.ROOT] == true -> {
                refreshKeepAliveStatus()
            }
        }
    }

    private fun runKeepAliveApply(trigger: String) {
        if (_busyTask.value != null) return
        val title = "Root process keep alive"
        _busyTask.value = title
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                keepAliveRepository.applyKeepAlive(trigger = trigger)
            }
            _busyTask.value = null
            if (result.ok) {
                emitMessage(result.summary)
            } else {
                _failureDialog.value = TaskFailure(title, result.detail)
            }
            if (_environment.value.isChecking) {
                refreshKeepAliveStatus()
            } else {
                refreshEnvironment()
            }
        }
    }

    private fun runKeepAliveRestoreDefaults() {
        if (_busyTask.value != null) return
        val title = "Restore system default policy"
        _busyTask.value = title
        viewModelScope.launch {
            keepAliveScheduler.cancelAll()
            val result = withContext(Dispatchers.IO) {
                keepAliveRepository.restoreDefaults()
            }
            _busyTask.value = null
            if (result.ok) {
                emitMessage(result.summary)
            } else {
                _failureDialog.value = TaskFailure(title, result.detail)
            }
            if (_environment.value.isChecking) {
                refreshKeepAliveStatus()
            } else {
                refreshEnvironment()
            }
        }
    }

    private fun refreshHealthSummary() {
        if (_healthBridge.value.isLoadingSummary) return
        _healthBridge.update { it.copy(isLoadingSummary = true) }
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) { healthBridgeRepository.loadSummary() }
            _healthBridge.value = summary
        }
    }

    private fun runHealthSyncNow() {
        if (_busyTask.value != null) return
        _busyTask.value = "Silently sync health data..."
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                healthBridgeRepository.runSilentSync(
                    trigger = "manual_silent",
                    skipDump = false,
                )
            }
            _busyTask.value = null
            if (result.ok) {
                emitMessage(result.summary)
            } else {
                _failureDialog.value = TaskFailure("Silently sync health data", result.detail)
            }
            refreshHealthSummary()
        }
    }

    private fun runHealthDump() {
        if (_busyTask.value != null) return
        val title = "Export watch health data"
        _busyTask.value = title
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { healthBridgeRepository.requestDump(fullDump = true) }
            _busyTask.value = null
            if (result.ok) {
                emitMessage(result.summary)
            } else {
                _failureDialog.value = TaskFailure(title, result.detail)
            }
            refreshHealthSummary()
        }
    }

    private fun runHealthPush() {
        if (_busyTask.value != null) return
        val title = "Write to Xiaomi Sports Health"
        _busyTask.value = title
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { healthBridgeRepository.pushToMiHealth() }
            _busyTask.value = null
            if (result.ok) {
                emitMessage(result.summary)
            } else {
                _failureDialog.value = TaskFailure(title, result.detail)
            }
            refreshHealthSummary()
        }
    }

    private fun runRootAction(
        title: String,
        successMessage: String = "$title: Complete",
        onSuccess: () -> Unit = {},
        operation: () -> ShellResult,
    ) {
        if (_busyTask.value != null) return
        _busyTask.value = title
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) { operation() }
            _busyTask.value = null
            if (out.ok) {
                emitMessage(successMessage)
                onSuccess()
            } else {
                _failureDialog.value = TaskFailure(title, out.text.ifBlank { "exit=${out.code}" })
            }
            refreshEnvironment()
        }
    }

    private fun maybeAutoCheckUpdate() {
        if (!updateRepository.shouldAutoCheck()) return
        checkUpdate(manual = false)
    }

    private fun setUpdateChannel(channel: UpdateChannel) {
        if (_update.value.channel == channel) return
        updateRepository.setChannel(channel)
        updateCheckJob?.cancel()
        updateCheckJob = null
        cancelUpdateDownload(silent = true)
        _update.value = UpdateState(
            channel = channel,
            isChecking = false,
            available = null,
            statusMessage = null,
            dismissedBanner = false,
            download = UpdateDownloadState.Idle,
        )
        checkUpdate(manual = true, channel = channel)
        if (_watchPluginUpdate.value.hasChecked) {
            checkWatchPluginUpdate(manual = false, channel = channel)
        }
    }

    private fun checkUpdate(
        manual: Boolean,
        channel: UpdateChannel = _update.value.channel,
    ) {
        if (_update.value.isChecking && updateCheckJob?.isActive == true) return
        _update.update {
            it.copy(
                channel = channel,
                isChecking = true,
                statusMessage = if (manual) "Checking for ${channel.label} updates…" else it.statusMessage,
            )
        }
        updateCheckJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { updateRepository.check(channel = channel) }
            // Ignore stale result if the user switched channels while the request was in flight.
            if (_update.value.channel != channel) return@launch
            updateRepository.markChecked()
            when (result) {
                is UpdateCheckResult.Available -> {
                    val info = result.info
                    val currentDownload = _update.value.download
                    val nextDownload = when {
                        currentDownload is UpdateDownloadState.Downloading && currentDownload.tag == info.tag ->
                            currentDownload

                        else -> {
                            if (currentDownload is UpdateDownloadState.Downloading) {
                                cancelUpdateDownload(silent = true)
                            }
                            withContext(Dispatchers.IO) { resolveCachedDownloadState(info) }
                        }
                    }
                    _update.value = UpdateState(
                        channel = channel,
                        isChecking = false,
                        available = info,
                        statusMessage = null,
                        dismissedBanner = false,
                        download = nextDownload,
                    )
                    if (manual) {
                        val badge = if (info.isPrerelease) "beta version " else ""
                        emitMessage("Found new version ${badge}${info.tag}")
                    }
                }

                UpdateCheckResult.UpToDate -> {
                    cancelUpdateDownload(silent = true)
                    _update.update {
                        it.copy(
                            channel = channel,
                            isChecking = false,
                            available = null,
                            statusMessage = "${channel.label} is already the latest version",
                            download = UpdateDownloadState.Idle,
                        )
                    }
                    if (manual) emitMessage("${channel.label} is already the latest version ${BuildConfig.VERSION_NAME}")
                }

                is UpdateCheckResult.Failed -> {
                    val statusText = "Check failed: ${result.message}"
                    _update.update {
                        it.copy(
                            channel = channel,
                            isChecking = false,
                            statusMessage = statusText,
                        )
                    }
                    if (manual) emitMessage(statusText, isError = true)
                }
            }
        }
    }

    private fun resolveCachedDownloadState(info: UpdateInfo): UpdateDownloadState {
        val cached = updateDownloader.findCachedApk(info) ?: return UpdateDownloadState.Idle
        return when (updateInstaller.verifyApk(cached)) {
            is ApkVerificationResult.Valid -> UpdateDownloadState.ReadyToInstall(
                tag = info.tag,
                filePath = cached.absolutePath,
                fileSizeBytes = cached.length(),
                needsInstallPermission = !updateInstaller.canRequestPackageInstalls(),
            )

            is ApkVerificationResult.Invalid -> {
                cached.delete()
                UpdateDownloadState.Idle
            }
        }
    }

    private fun downloadUpdate(forceRedownload: Boolean) {
        val info = _update.value.available ?: return
        val currentDownload = _update.value.download
        if (!forceRedownload &&
            currentDownload is UpdateDownloadState.Downloading &&
            currentDownload.tag == info.tag &&
            updateDownloadJob?.isActive == true
        ) {
            return
        }

        cancelUpdateDownload(silent = true)
        pendingInstallAfterPermission = false

        val cancelFlag = AtomicBoolean(false)
        updateDownloadCancelFlag = cancelFlag
        _update.update {
            it.copy(
                download = UpdateDownloadState.Downloading(
                    tag = info.tag,
                    downloadedBytes = 0L,
                    totalBytes = info.apkSizeBytes ?: -1L,
                    bytesPerSecond = 0L,
                ),
            )
        }

        updateDownloadJob = viewModelScope.launch {
            if (forceRedownload) {
                withContext(Dispatchers.IO) { updateDownloader.clearApkForTag(info.tag) }
            } else {
                val cachedState = withContext(Dispatchers.IO) { resolveCachedDownloadState(info) }
                if (cachedState is UpdateDownloadState.ReadyToInstall) {
                    if (_update.value.available?.tag == info.tag) {
                        _update.update { it.copy(download = cachedState) }
                        launchInstallOrRequestPermission(File(cachedState.filePath), info.tag)
                    }
                    return@launch
                }
            }

            val result = withContext(Dispatchers.IO) {
                updateDownloader.download(
                    info = info,
                    isCancelled = { cancelFlag.get() || !isActive },
                    onProgress = { downloaded, total, bytesPerSecond ->
                        if (!cancelFlag.get()) {
                            _update.update { state ->
                                if (state.available?.tag != info.tag) return@update state
                                state.copy(
                                    download = UpdateDownloadState.Downloading(
                                        tag = info.tag,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        bytesPerSecond = bytesPerSecond,
                                    ),
                                )
                            }
                        }
                    },
                )
            }

            if (_update.value.available?.tag != info.tag) return@launch

            when (result) {
                is UpdateDownloadResult.Success -> {
                    val verification = withContext(Dispatchers.IO) {
                        updateInstaller.verifyApk(result.file)
                    }
                    when (verification) {
                        is ApkVerificationResult.Valid -> {
                            val canInstall = updateInstaller.canRequestPackageInstalls()
                            _update.update {
                                it.copy(
                                    download = UpdateDownloadState.ReadyToInstall(
                                        tag = info.tag,
                                        filePath = result.file.absolutePath,
                                        fileSizeBytes = result.fileSizeBytes,
                                        needsInstallPermission = !canInstall,
                                    ),
                                )
                            }
                            launchInstallOrRequestPermission(result.file, info.tag)
                        }

                        is ApkVerificationResult.Invalid -> {
                            withContext(Dispatchers.IO) { result.file.delete() }
                            _update.update {
                                it.copy(download = UpdateDownloadState.Failed(info.tag, verification.reason))
                            }
                            emitMessage(verification.reason, isError = true)
                        }
                    }
                }

                UpdateDownloadResult.Cancelled -> {
                    _update.update { state ->
                        if (state.download is UpdateDownloadState.Downloading) {
                            state.copy(download = UpdateDownloadState.Idle)
                        } else {
                            state
                        }
                    }
                }

                is UpdateDownloadResult.Failed -> {
                    _update.update {
                        it.copy(download = UpdateDownloadState.Failed(info.tag, result.message))
                    }
                    emitMessage("Download failed: ${result.message}", isError = true)
                }
            }
        }
    }

    private fun cancelUpdateDownload(silent: Boolean = false) {
        updateDownloadCancelFlag.set(true)
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        pendingInstallAfterPermission = false
        val wasDownloading = _update.value.download is UpdateDownloadState.Downloading
        if (wasDownloading) {
            _update.update { it.copy(download = UpdateDownloadState.Idle) }
            if (!silent) emitMessage("Update download canceled")
        }
    }

    private fun installDownloadedUpdate() {
        val ready = _update.value.download as? UpdateDownloadState.ReadyToInstall ?: return
        val file = File(ready.filePath)
        if (!file.isFile) {
            _update.update {
                it.copy(download = UpdateDownloadState.Failed(ready.tag, "The installation package has been cleaned, please download again"))
            }
            emitMessage("The installation package does not exist, please download it again", isError = true)
            return
        }
        launchInstallOrRequestPermission(file, ready.tag)
    }

    private fun launchInstallOrRequestPermission(file: File, tag: String) {
        if (!updateInstaller.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = true
            _update.update { state ->
                val cur = state.download
                if (cur is UpdateDownloadState.ReadyToInstall && cur.tag == tag) {
                    state.copy(download = cur.copy(needsInstallPermission = true))
                } else {
                    state
                }
            }
            emitMessage("Please allow WearBridge to install unknown applications. Return after authorization to install.")
            emitIntent("Unable to open \"Install unknown applications\" permission setting") { ctx ->
                updateInstaller.openUnknownSourcesSettings(ctx)
            }
            return
        }
        pendingInstallAfterPermission = false
        _update.update { state ->
            val cur = state.download
            if (cur is UpdateDownloadState.ReadyToInstall && cur.tag == tag && cur.needsInstallPermission) {
                state.copy(download = cur.copy(needsInstallPermission = false))
            } else {
                state
            }
        }
        emitIntent("Unable to pull up system installer") { ctx ->
            updateInstaller.launchInstaller(ctx, file)
        }
    }

    private fun syncUpdateInstallPermissionOnResume() {
        val ready = _update.value.download as? UpdateDownloadState.ReadyToInstall ?: return
        val canInstall = updateInstaller.canRequestPackageInstalls()
        if (ready.needsInstallPermission != !canInstall) {
            _update.update { state ->
                val cur = state.download
                if (cur is UpdateDownloadState.ReadyToInstall && cur.tag == ready.tag) {
                    state.copy(download = cur.copy(needsInstallPermission = !canInstall))
                } else {
                    state
                }
            }
        }
        if (pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false
            if (canInstall) {
                val file = File(ready.filePath)
                if (file.isFile) {
                    emitIntent("Unable to pull up system installer") { ctx ->
                        updateInstaller.launchInstaller(ctx, file)
                    }
                }
            }
        }
    }

    private fun runCompatScanAll(force: Boolean) {
        viewModelScope.launch {
            val outcomes = withContext(Dispatchers.IO) {
                compatScanOrchestrator.refreshLspScope()
                compatScanOrchestrator.scanStalePackages(force = force)
            }
            val scanned = outcomes.values.count { it is PackageScanOutcome.Scanned }
            val upToDate = outcomes.values.count { it is PackageScanOutcome.UpToDate }
            val failed = outcomes.values.count { it is PackageScanOutcome.Failed }
            val msg = when {
                failed > 0 -> "Compatibility scan completed: $scanned items updated, $upToDate items cached, $failed items failed"
                scanned > 0 -> "Compatibility scan completed: $scanned target apps scanned"
                upToDate > 0 -> "All $upToDate installed app caches are up to date"
                else -> "No installed scoped target app detected"
            }
            emitMessage(msg, isError = failed > 0)
        }
    }

    private fun runCompatScanPackage(packageName: String, force: Boolean) {
        val label = TargetPackageLabels.displayName(packageName)
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                compatScanOrchestrator.scanPackage(packageName, force = force)
            }
            when (outcome) {
                is PackageScanOutcome.Scanned -> emitMessage("Rescanned $label")
                is PackageScanOutcome.UpToDate -> emitMessage("$label cache is already up to date")
                PackageScanOutcome.NotInstalled -> emitMessage("$label not installed", isError = true)
                is PackageScanOutcome.Failed -> emitMessage("Scan $label failed: ${outcome.error}", isError = true)
            }
        }
    }

    private fun resetUnitCircuitBreaker(packageName: String, unitId: String) {
        viewModelScope.launch {
            val nextGen = withContext(Dispatchers.IO) {
                compatRepository.resetCircuitBreaker(packageName, unitId)
            }
            emitMessage("The $unitId circuit breaker status has been reset (generation #$nextGen) and will take effect again after restarting the target application.")
        }
    }

    private fun setUnitOverride(packageName: String, unitId: String, override: UnitOverride?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                compatRepository.setUnitOverride(packageName, unitId, override)
            }
            val desc = when (override) {
                UnitOverride.FORCE_DISABLE -> "$unitId has been forcibly disabled"
                UnitOverride.FORCE_ENABLE -> "Security detection coverage turned on for $unitId"
                null -> "$unitId automatic compatibility policy restored"
            }
            emitMessage("$desc, it will take effect after restarting the target application.")
        }
    }

    private fun requestLspScope(packageName: String) {
        val label = TargetPackageLabels.displayName(packageName)
        val service = RemoteConfigPublisher.currentService()
        if (service == null) {
            emitMessage("The LSPosed service is not bound, please open the LSPosed manager and manually check $label", isError = true)
            return
        }
        try {
            service.requestScope(
                listOf(packageName),
                object : XposedService.OnScopeEventListener {
                    override fun onScopeRequestApproved(approved: List<String>) {
                        viewModelScope.launch(Dispatchers.IO) {
                            compatScanOrchestrator.refreshLspScope()
                        }
                        emitMessage("$label has been added to the LSPosed scope and will take effect after restarting the target application.")
                    }

                    override fun onScopeRequestFailed(message: String) {
                        val detail = message.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                        emitMessage("Request $label scope failed$detail", isError = true)
                    }
                },
            )
        } catch (t: Throwable) {
            emitMessage("Unable to request scope: ${t.message ?: t.javaClass.simpleName}", isError = true)
        }
    }

    private fun restartTargetPackage(packageName: String) {
        val label = TargetPackageLabels.displayName(packageName)
        runRootAction(
            title = "Restart $label",
            successMessage = "$label has been stopped, Hook will be reloaded the next time it is pulled up",
        ) { systemGateway.stopPackage(packageName) }
    }

    private fun buildDiagnosticEnv(): CompatDiagnosticEnv = CompatDiagnosticEnv(
        moduleVersionName = BuildConfig.VERSION_NAME,
        moduleVersionCode = BuildConfig.VERSION_CODE,
        xposedApiVersion = ModuleStatus.apiVersion(),
        androidSdkInt = Build.VERSION.SDK_INT,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
        specRevision = WearBridgeHookCatalog.specRevision,
        romProfile = container.deviceCapabilities.value.profile,
    )

    private fun exportCompatDiagnostics(packageName: String?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bundle = DiagnosticDumpBuilder.build(
                        env = buildDiagnosticEnv(),
                        state = compatRepository.state.value,
                        manifests = compatRepository.allManifests(),
                        filterPackageName = packageName,
                        adaptationState = _adaptationState.value,
                    )
                    val file = DiagnosticDumpBuilder.writeToCache(appContext.cacheDir, bundle)
                    val uri = FileProvider.getUriForFile(
                        appContext,
                        "${BuildConfig.APPLICATION_ID}.fileprovider",
                        file,
                    )
                    uri to bundle.fileName
                }
            }
            result.onSuccess { (uri, fileName) ->
                _effects.tryEmit(
                    AppUiEffect.ShareFile(
                        uri = uri,
                        mimeType = "application/json",
                        title = "Export diagnostic report ($fileName)",
                    ),
                )
            }.onFailure { err ->
                emitMessage("Failed to export diagnostic report: ${err.message ?: err.javaClass.simpleName}", isError = true)
            }
        }
    }

    private fun copyCompatDiagnosticsSummary(packageName: String?) {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                DiagnosticDumpBuilder.build(
                    env = buildDiagnosticEnv(),
                    state = compatRepository.state.value,
                    manifests = compatRepository.allManifests(),
                    filterPackageName = packageName,
                    adaptationState = _adaptationState.value,
                )
            }
            val label = packageName?.let { "${TargetPackageLabels.displayName(it)} Diagnosis Summary" } ?: "Compatibility diagnostic summary"
            _effects.tryEmit(AppUiEffect.CopyToClipboard(label = label, text = bundle.markdownSummary))
        }
    }

    private fun observeWatchPluginVersion() {
        viewModelScope.launch {
            watchPluginRepository.state.collect { pluginState ->
                val reported = VersionComparator.normalizeVersion(pluginState.appVersion)
                if (reported.isEmpty()) return@collect
                watchPluginUpdateRepository.recordLiveWatchVersion(reported)
                _watchPluginUpdate.update { current ->
                    val latest = current.latestRelease
                    val hasUpdate = latest == null || VersionComparator.isNewer(latest.version, reported)
                    val statusMessage = if (latest != null) {
                        formatWatchPluginUpdateStatus(
                            latest = latest,
                            installedVersion = reported,
                            hasUpdate = hasUpdate,
                        )
                    } else {
                        current.statusMessage
                    }
                    current.copy(
                        installedVersion = reported,
                        versionSource = WatchPluginVersionSource.LIVE_WATCH,
                        hasUpdate = latest != null && hasUpdate,
                        statusMessage = statusMessage,
                    )
                }
            }
        }
    }

    private fun observeWatchPluginPushStatus() {
        viewModelScope.launch {
            watchApkRepository.status.collect { status ->
                val activePush = activeWatchPluginPush ?: return@collect
                if (status.lastAtMs > 0L && status.lastAtMs < activePush.startedAtMs) {
                    return@collect
                }
                when (status.stage) {
                    WatchApkPushStage.SENDING -> {
                        _watchPluginUpdate.update { current ->
                            current.copy(
                                installPhase = WatchPluginInstallPhase.Pushing(
                                    tag = activePush.tag,
                                    transport = status.lastTransport,
                                    detail = status.lastMessage.ifBlank { "Pushing watch plugin ${activePush.tag} to watch…" },
                                ),
                            )
                        }
                    }

                    WatchApkPushStage.SENT -> {
                        if (status.lastSuccess == true) {
                            activeWatchPluginPush = null
                            watchPluginUpdateRepository.recordPushedVersion(activePush.version)
                            val known = watchPluginUpdateRepository.knownVersion()
                            val detail = status.lastMessage.ifBlank {
                                "The watch plug-in ${activePush.tag} has been pushed to the watch. Please click \"Install\" on the watch screen to confirm."
                            }
                            _watchPluginUpdate.update { current ->
                                val latest = current.latestRelease
                                val hasUpdate = latest != null && (
                                    known.version == null ||
                                        VersionComparator.isNewer(latest.version, known.version)
                                    )
                                current.copy(
                                    installedVersion = known.version,
                                    versionSource = known.source,
                                    hasUpdate = hasUpdate,
                                    statusMessage = if (latest != null) {
                                        formatWatchPluginUpdateStatus(
                                            latest = latest,
                                            installedVersion = known.version,
                                            hasUpdate = hasUpdate,
                                        )
                                    } else {
                                        current.statusMessage
                                    },
                                    installPhase = WatchPluginInstallPhase.Pushed(
                                        tag = activePush.tag,
                                        detail = detail,
                                        pushedAtMs = status.lastAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                    ),
                                )
                            }
                            emitMessage(detail)
                        }
                    }

                    WatchApkPushStage.FAILED -> {
                        activeWatchPluginPush = null
                        val reason = status.lastMessage.ifBlank { "Pushing the watch plug-in to the watch failed" }
                        _watchPluginUpdate.update { current ->
                            current.copy(
                                installPhase = WatchPluginInstallPhase.Failed(
                                    tag = activePush.tag,
                                    message = reason,
                                    canRetryPushOnly = true,
                                ),
                            )
                        }
                    }

                    WatchApkPushStage.IDLE -> {
                        activeWatchPluginPush = null
                        _watchPluginUpdate.update { current ->
                            if (current.installPhase is WatchPluginInstallPhase.Pushing) {
                                current.copy(installPhase = WatchPluginInstallPhase.Idle)
                            } else {
                                current
                            }
                        }
                    }

                    WatchApkPushStage.STAGING -> Unit
                }
            }
        }
    }

    private fun checkWatchPluginUpdate(
        manual: Boolean,
        channel: UpdateChannel = _update.value.channel,
    ) {
        if (_watchPluginUpdate.value.isChecking && watchPluginCheckJob?.isActive == true) return
        _watchPluginUpdate.update {
            it.copy(
                isChecking = true,
                statusMessage = if (manual) "Detecting watch plugin updates..." else it.statusMessage,
            )
        }
        watchPluginCheckJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                watchPluginUpdateRepository.check(channel = channel)
            }
            watchPluginUpdateRepository.markChecked()
            when (result) {
                is WatchPluginUpdateCheckResult.Resolved -> {
                    val latest = result.latest
                    val currentPhase = _watchPluginUpdate.value.installPhase
                    val nextPhase = when {
                        currentPhase is WatchPluginInstallPhase.Downloading && currentPhase.tag == latest.tag ->
                            currentPhase

                        currentPhase is WatchPluginInstallPhase.Pushing && currentPhase.tag == latest.tag ->
                            currentPhase

                        currentPhase is WatchPluginInstallPhase.Pushed && currentPhase.tag == latest.tag ->
                            currentPhase

                        else -> withContext(Dispatchers.IO) {
                            resolveCachedWatchPluginPhase(latest)
                        }
                    }
                    val statusText = formatWatchPluginUpdateStatus(
                        latest = latest,
                        installedVersion = result.installedVersion,
                        hasUpdate = result.hasUpdate,
                    )
                    _watchPluginUpdate.update {
                        it.copy(
                            isChecking = false,
                            hasChecked = true,
                            installedVersion = result.installedVersion,
                            versionSource = result.versionSource,
                            latestRelease = latest,
                            hasUpdate = result.hasUpdate,
                            usedPrereleaseFallback = result.usedPrereleaseFallback,
                            statusMessage = statusText,
                            installPhase = nextPhase,
                        )
                    }
                    if (manual) emitMessage(statusText)
                }

                WatchPluginUpdateCheckResult.NoReleaseFound -> {
                    val msg = "There is currently no released version in the watch plug-in warehouse"
                    _watchPluginUpdate.update {
                        it.copy(
                            isChecking = false,
                            hasChecked = true,
                            latestRelease = null,
                            hasUpdate = false,
                            usedPrereleaseFallback = false,
                            statusMessage = msg,
                        )
                    }
                    if (manual) emitMessage(msg)
                }

                is WatchPluginUpdateCheckResult.Failed -> {
                    val msg = "Watch plug-in detection failed: ${result.message}"
                    _watchPluginUpdate.update {
                        it.copy(
                            isChecking = false,
                            hasChecked = true,
                            statusMessage = msg,
                        )
                    }
                    if (manual) emitMessage(msg, isError = true)
                }
            }
        }
    }

    private fun resolveCachedWatchPluginPhase(info: UpdateInfo): WatchPluginInstallPhase {
        val cached = watchPluginUpdateDownloader.findCachedApk(info) ?: return WatchPluginInstallPhase.Idle
        return when (WatchPluginUpdateRepository.verifyDownloadedApk(cached, info)) {
            WatchPluginApkVerification.Valid -> WatchPluginInstallPhase.ReadyToPush(
                tag = info.tag,
                filePath = cached.absolutePath,
                fileSizeBytes = cached.length(),
            )

            is WatchPluginApkVerification.Invalid -> {
                cached.delete()
                WatchPluginInstallPhase.Idle
            }
        }
    }

    private fun installWatchPluginUpdate(forceRedownload: Boolean) {
        if (watchApkRepository.currentStatus().stage == WatchApkPushStage.SENDING) {
            emitMessage("The installation package is currently being pushed to the watch, please wait for completion.", isError = true)
            return
        }
        val currentPhase = _watchPluginUpdate.value.installPhase
        if (!forceRedownload &&
            (currentPhase is WatchPluginInstallPhase.Downloading ||
                currentPhase is WatchPluginInstallPhase.Verifying ||
                currentPhase is WatchPluginInstallPhase.Pushing) &&
            watchPluginInstallJob?.isActive == true
        ) {
            return
        }

        cancelWatchPluginDownload(silent = true)
        val cancelFlag = AtomicBoolean(false)
        watchPluginDownloadCancelFlag = cancelFlag

        watchPluginInstallJob = viewModelScope.launch {
            val info = _watchPluginUpdate.value.latestRelease ?: run {
                _watchPluginUpdate.update {
                    it.copy(isChecking = true, statusMessage = "Getting the latest version of the watch plug-in...")
                }
                val checked = withContext(Dispatchers.IO) {
                    watchPluginUpdateRepository.check(channel = _update.value.channel)
                }
                watchPluginUpdateRepository.markChecked()
                when (checked) {
                    is WatchPluginUpdateCheckResult.Resolved -> {
                        val statusText = formatWatchPluginUpdateStatus(
                            latest = checked.latest,
                            installedVersion = checked.installedVersion,
                            hasUpdate = checked.hasUpdate,
                        )
                        _watchPluginUpdate.update {
                            it.copy(
                                isChecking = false,
                                hasChecked = true,
                                installedVersion = checked.installedVersion,
                                versionSource = checked.versionSource,
                                latestRelease = checked.latest,
                                hasUpdate = checked.hasUpdate,
                                usedPrereleaseFallback = checked.usedPrereleaseFallback,
                                statusMessage = statusText,
                            )
                        }
                        checked.latest
                    }

                    WatchPluginUpdateCheckResult.NoReleaseFound -> {
                        val msg = "There is currently no installation version in the watch plug-in warehouse"
                        _watchPluginUpdate.update {
                            it.copy(isChecking = false, hasChecked = true, statusMessage = msg)
                        }
                        emitMessage(msg, isError = true)
                        return@launch
                    }

                    is WatchPluginUpdateCheckResult.Failed -> {
                        val msg = "Failed to obtain watch plug-in version: ${checked.message}"
                        _watchPluginUpdate.update {
                            it.copy(isChecking = false, hasChecked = true, statusMessage = msg)
                        }
                        emitMessage(msg, isError = true)
                        return@launch
                    }
                }
            }

            if (forceRedownload) {
                withContext(Dispatchers.IO) { watchPluginUpdateDownloader.clearApkForTag(info.tag) }
            } else {
                val cached = withContext(Dispatchers.IO) {
                    watchPluginUpdateDownloader.findCachedApk(info)?.takeIf { file ->
                        WatchPluginUpdateRepository.verifyDownloadedApk(file, info) is WatchPluginApkVerification.Valid
                    }
                }
                if (cached != null) {
                    stageAndPushWatchPlugin(cached, info)
                    return@launch
                }
            }

            _watchPluginUpdate.update {
                it.copy(
                    installPhase = WatchPluginInstallPhase.Downloading(
                        tag = info.tag,
                        downloadedBytes = 0L,
                        totalBytes = info.apkSizeBytes ?: -1L,
                        bytesPerSecond = 0L,
                    ),
                )
            }

            val downloadResult = withContext(Dispatchers.IO) {
                watchPluginUpdateDownloader.download(
                    info = info,
                    isCancelled = { cancelFlag.get() || !isActive },
                    onProgress = { downloaded, total, bytesPerSecond ->
                        if (!cancelFlag.get()) {
                            _watchPluginUpdate.update { state ->
                                state.copy(
                                    installPhase = WatchPluginInstallPhase.Downloading(
                                        tag = info.tag,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        bytesPerSecond = bytesPerSecond,
                                    ),
                                )
                            }
                        }
                    },
                )
            }

            when (downloadResult) {
                is UpdateDownloadResult.Success -> {
                    _watchPluginUpdate.update {
                        it.copy(installPhase = WatchPluginInstallPhase.Verifying(info.tag))
                    }
                    val verification = withContext(Dispatchers.IO) {
                        WatchPluginUpdateRepository.verifyDownloadedApk(downloadResult.file, info)
                    }
                    when (verification) {
                        WatchPluginApkVerification.Valid -> {
                            stageAndPushWatchPlugin(downloadResult.file, info)
                        }

                        is WatchPluginApkVerification.Invalid -> {
                            withContext(Dispatchers.IO) { downloadResult.file.delete() }
                            _watchPluginUpdate.update {
                                it.copy(
                                    installPhase = WatchPluginInstallPhase.Failed(
                                        tag = info.tag,
                                        message = verification.reason,
                                    ),
                                )
                            }
                            emitMessage(verification.reason, isError = true)
                        }
                    }
                }

                UpdateDownloadResult.Cancelled -> {
                    _watchPluginUpdate.update { state ->
                        if (state.installPhase is WatchPluginInstallPhase.Downloading) {
                            state.copy(installPhase = WatchPluginInstallPhase.Idle)
                        } else {
                            state
                        }
                    }
                }

                is UpdateDownloadResult.Failed -> {
                    _watchPluginUpdate.update {
                        it.copy(
                            installPhase = WatchPluginInstallPhase.Failed(
                                tag = info.tag,
                                message = downloadResult.message,
                            ),
                        )
                    }
                    emitMessage("Watch plug-in download failed: ${downloadResult.message}", isError = true)
                }
            }
        }
    }

    private suspend fun stageAndPushWatchPlugin(apkFile: File, info: UpdateInfo) {
        val preferredName = info.apkFileName?.takeIf { it.isNotBlank() }
            ?: UpdateDownloader.apkFileNameForTag(
                tag = info.tag,
                filePrefix = UpdateDownloader.WATCH_PLUGIN_FILE_PREFIX,
            )
        val stageResult = withContext(Dispatchers.IO) {
            watchApkRepository.stageApkFromFile(apkFile, preferredFileName = preferredName)
        }
        val staged = when (stageResult) {
            is WatchApkStageResult.Ready -> stageResult.apk
            is WatchApkStageResult.Invalid -> {
                _watchPluginUpdate.update {
                    it.copy(
                        installPhase = WatchPluginInstallPhase.Failed(
                            tag = info.tag,
                            message = stageResult.reason,
                        ),
                    )
                }
                emitMessage(stageResult.reason, isError = true)
                return
            }
        }

        if (staged.packageName != PackageNames.MODULE) {
            val reason = "Watch plug-in application ID mismatch (${staged.packageName})"
            withContext(Dispatchers.IO) { apkFile.delete() }
            _watchPluginUpdate.update {
                it.copy(
                    installPhase = WatchPluginInstallPhase.Failed(
                        tag = info.tag,
                        message = reason,
                    ),
                )
            }
            emitMessage(reason, isError = true)
            return
        }

        val mode = watchApkRepository.currentTransferMode()
        val pushStartedAt = System.currentTimeMillis()
        activeWatchPluginPush = ActiveWatchPluginPush(
            tag = info.tag,
            version = info.version,
            startedAtMs = pushStartedAt,
        )
        _watchPluginUpdate.update {
            it.copy(
                installPhase = WatchPluginInstallPhase.Pushing(
                    tag = info.tag,
                    transport = if (mode.preferWifiDirect) {
                        WatchApkTransport.WIFI_DIRECT
                    } else {
                        WatchApkTransport.BLUETOOTH
                    },
                    detail = "Sending ${info.tag} to watch plug-in…",
                ),
            )
        }

        val pushResult = withContext(Dispatchers.IO) {
            watchApkRepository.pushStagedApk(staged = staged, mode = mode)
        }
        emitMessage(pushResult.message, isError = !pushResult.ok)
        if (pushResult.ok) {
            scheduleWatchApkTimeout(staged)
        } else {
            activeWatchPluginPush = null
            _watchPluginUpdate.update {
                it.copy(
                    installPhase = WatchPluginInstallPhase.Failed(
                        tag = info.tag,
                        message = pushResult.message,
                        canRetryPushOnly = true,
                    ),
                )
            }
        }
    }

    private fun cancelWatchPluginDownload(silent: Boolean = false) {
        watchPluginDownloadCancelFlag.set(true)
        watchPluginInstallJob?.cancel()
        watchPluginInstallJob = null
        val wasDownloading = _watchPluginUpdate.value.installPhase is WatchPluginInstallPhase.Downloading
        if (wasDownloading) {
            _watchPluginUpdate.update { it.copy(installPhase = WatchPluginInstallPhase.Idle) }
            if (!silent) emitMessage("Download of watch plug-in canceled")
        }
    }

    private fun formatWatchPluginUpdateStatus(
        latest: UpdateInfo,
        installedVersion: String?,
        hasUpdate: Boolean,
    ): String = when {
        installedVersion == null -> {
            val badge = if (latest.isPrerelease) "beta version " else ""
            "The latest version ${badge}${latest.tag}, which can be downloaded and installed directly to the watch"
        }

        hasUpdate -> {
            val badge = if (latest.isPrerelease) "beta version " else ""
            "Found watch plugin update ${badge}${latest.tag} (currently v$installedVersion)"
        }

        else -> "The watch plug-in is already the latest version (v$installedVersion)"
    }

    private fun emitMessage(message: String, isError: Boolean = false) {
        _effects.tryEmit(AppUiEffect.ShowMessage(message = message, isError = isError))
    }

    private fun emitIntent(fallbackMessage: String, launcher: (Context) -> Boolean) {
        _effects.tryEmit(AppUiEffect.LaunchIntent(action = launcher, fallbackMessage = fallbackMessage))
    }

    private fun WifiSyncStatus.toUiState(isSyncing: Boolean): WifiSyncUiState = WifiSyncUiState(
        isSyncing = isSyncing,
        lastResultText = lastMessage.takeIf { it.isNotBlank() },
        lastSyncedCount = lastNetworkCount,
        lastSyncedAt = lastSyncAtMs,
        lastSuccess = lastSuccess,
    )

    private fun WatchApkPushStatus.toUiState(
        transferMode: WatchApkTransferMode,
        stagedApk: StagedWatchApk?,
        isStaging: Boolean,
    ): WatchApkInstallUiState = WatchApkInstallUiState(
        transferMode = transferMode,
        stagedApk = stagedApk,
        isStaging = isStaging,
        stage = stage,
        lastResultText = lastMessage.takeIf { it.isNotBlank() },
        lastTransport = lastTransport,
        lastAtMs = lastAtMs,
        lastSuccess = lastSuccess,
    )

    companion object {
        private const val WATCH_APK_ACK_TIMEOUT_MS = 10_000L
        private const val WATCH_APK_TIMEOUT_MS = 120_000L
    }
}
