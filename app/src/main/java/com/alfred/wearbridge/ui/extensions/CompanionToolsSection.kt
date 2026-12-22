package com.alfred.wearbridge.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme

/**
 * Watch companion ecosystem tools card rendered inside Extensions Seg 0 ("Ecosystem Unlock"):
 * 1. Watch APK Installer (push local `.apk` via watch plugin Bluetooth / Wi-Fi Direct without ADB)
 * 2. Watch Voice Recorder enhancement (Wi-Fi Direct high-speed transfer + Mi Sound Recorder import)
 * 3. Watch Camera Controller for Xiaomi Camera (experimental remote shutter / zoom / thumbnail)
 */
@Composable
fun CompanionToolsSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val config = state.config

    val recorderEnabled = config.voiceRecorderEnhanceEnabled || config.voiceRecorderMiImport
    val activeToolCount = listOf(
        recorderEnabled,
        config.cameraControllerEnabled,
    ).count { it }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeader(
            title = "Watch Eco Tools",
            subtitle = "Push installation APK, high-speed import of recording and remote control of Xiaomi camera",
            badgeText = "$activeToolCount/2 switch is enabled",
            badgeContentColor = if (activeToolCount > 0) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (activeToolCount > 0) colors.primaryContainer else colors.well,
        )

        // 1. Watch APK Installer (Bluetooth / Wi-Fi Direct via hooked watch plugin)
        WatchApkInstallCard(
            state = state,
            onAction = onAction,
        )

        // 2. Watch Voice Recorder Enhancement
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Watch recording enhancement (Wi-Fi Direct speed up)",
                summary = "Unlock Wi-Fi Direct high-speed transmission of watch recorder and remove VoiceNote forced update pop-up window",
                checked = config.voiceRecorderEnhanceEnabled,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_VOICE_RECORDER_ENHANCE_ENABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleVoiceRecorderEnhance(enabled))
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Automatically import Xiaomi audio recorder",
                summary = "After receiving the watch recording file, it will be automatically imported into the Xiaomi recorder directory (Bluetooth transmission also works)",
                checked = config.voiceRecorderMiImport,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_VOICE_RECORDER_MI_IMPORT,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleVoiceRecorderMiImport(enabled))
                },
            )
        }

        // 3. Watch Camera Controller (Experimental)
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Watch remote control Xiaomi camera (experimental)",
                summary = "Unlock the watch camera controller app and support remote shutter, timed shooting, video recording, zoom and real-time thumbnail return",
                checked = config.cameraControllerEnabled,
                hookCompat = state.hookCompat,
                configSwitchKey = SyncConfig.KEY_CAMERA_CONTROLLER_ENABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { enabled ->
                    onAction(AppUiAction.ToggleCameraController(enabled))
                },
            )
        }
    }
}
