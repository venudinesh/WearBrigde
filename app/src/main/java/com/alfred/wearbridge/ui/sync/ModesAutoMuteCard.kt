package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.telemetry.WatchTelemetryState
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

/**
 * Watch mode & wrist-wearing automation card:
 * - Theater mode -> phone DND/silence sync
 * - Wearing watch + phone screen off -> automatic phone notification mute & instant restore
 */
@Composable
fun ModesAutoMuteCard(
    config: SyncConfig,
    telemetry: WatchTelemetryState,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
) {
    val theaterSummary = when (telemetry.theaterModeEnabled) {
        true -> "Watch is currently in cinema mode; automatically syncs mute"
        else -> "Links phone Do Not Disturb and mute when cinema mode is toggled on the watch"
    }
    val wearingSummary = when (telemetry.isWearing) {
        true -> "Watch is currently worn; automatically mutes phone notifications when the screen is off"
        else -> "Automatically mutes phone notification volume when the watch is worn and the phone screen is off"
    }

    Column(modifier = modifier) {
        SectionHeader(title = "Cinema and wearing a watch to mute sound")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Cinema mode linkage",
                summary = theaterSummary,
                checked = config.theaterModeSync,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_THEATER_MODE_SYNC,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.ToggleTheaterModeSync(checked))
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Auto-mute when watch is worn and screen is off",
                summary = wearingSummary,
                checked = config.wearingAutoMutePhone,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_WEARING_AUTO_MUTE_PHONE,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.ToggleWearingAutoMute(checked))
                },
            )
        }
    }
}
