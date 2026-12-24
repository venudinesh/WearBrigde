package com.alfred.wearbridge.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

/**
 * Watch Companion Tools via Samsung Watch Plugin channel:
 * 1. Companion switches (Voice Recorder boost, auto-import into Mi Recorder, remote Xiaomi Camera)
 * 2. Wireless ADB-free Watch APK Installer ([WatchApkInstallCard])
 */
@Composable
fun CompanionToolsSection(
    state: AppUiState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onInspectCompatPackage: (String) -> Unit = {},
) {
    val config = state.config

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WearBridgeTokens.SectionGap),
    ) {
        Column {
            SectionHeader(title = "Watch companion enhancements")
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            SurfaceCard {
                CompatAwareSwitchPreference(
                    title = "Watch recorder enhancement",
                    summary = "Enables Wi-Fi high-speed transfer and skips recorder update popups",
                    checked = config.voiceRecorderEnhanceEnabled,
                    hookCompat = state.hookCompat,
                    configSwitchKey = SyncConfig.KEY_VOICE_RECORDER_ENHANCE_ENABLED,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { enabled ->
                        onAction(AppUiAction.ToggleVoiceRecorderEnhance(enabled))
                    },
                )
                if (state.showVoiceRecorderMiImport) {
                    CardDivider()
                    CompatAwareSwitchPreference(
                        title = "Automatically import Xiaomi audio recorder",
                        summary = "Auto-archives watch recordings to the phone recorder directory",
                        checked = config.voiceRecorderMiImport,
                        hookCompat = state.hookCompat,
                        configSwitchKey = SyncConfig.KEY_VOICE_RECORDER_MI_IMPORT,
                        onInspectPackage = onInspectCompatPackage,
                        onCheckedChange = { enabled ->
                            onAction(AppUiAction.ToggleVoiceRecorderMiImport(enabled))
                        },
                    )
                }
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "Watch remote camera",
                    summary = "Unlocks camera controller remote shutter, video, zoom and live preview",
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

        Column {
            SectionHeader(title = "Install watch apps without wireless debugging")
            Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
            WatchApkInstallCard(
                state = state,
                onAction = onAction,
            )
        }
    }
}
