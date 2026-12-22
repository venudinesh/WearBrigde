package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.core.telemetry.WatchTelemetryState
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme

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
    val colors = WearBridgeTheme.colors
    val enabledCount = listOf(config.theaterModeSync, config.wearingAutoMutePhone).count { it }

    val theaterSummary = buildString {
        append("When the watch is in theater mode, it will synchronize and mute the phone, and when it is turned off, it will automatically resume according to the Do Not Disturb rule.")
        if (telemetry.theaterModeEnabled == true) {
            append("(The watch theater mode is currently on)")
        }
    }
    val wearingSummary = buildString {
        append("Automatically mute the phone notification sound when the watch is worn and the screen is off, and the original volume will be restored immediately after the screen is turned on or the watch is taken off.")
        when (telemetry.isWearing) {
            true -> append("(currently: worn)")
            false -> append("(currently: not worn)")
            null -> Unit
        }
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Cinema mode and wearing a watch to mute",
            badgeText = "$enabledCount/2",
            badgeContentColor = if (enabledCount > 0) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (enabledCount > 0) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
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
                title = "Wear a watch to turn off the screen and automatically mute your phone",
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
