package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

/**
 * Extended Clock & Calendar bridge card:
 * - Bidirectional Timer sync (Xiaomi DeskClock <-> Galaxy Watch Timer & Now Bar)
 * - World Clock city list sync
 * - Calendar enhancement (China holidays, incremental sync & cross-device reminder dismissal)
 */
@Composable
fun ClockCalendarCard(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    showClockSync: Boolean = true,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
) {
    Column(modifier = modifier) {
        SectionHeader(title = if (showClockSync) "Countdown, World Clock and Calendar" else "Calendar enhancement")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            if (showClockSync) {
                CompatAwareSwitchPreference(
                    title = "Countdown two-way sync",
                    summary = "Syncs watch countdowns and pushes live ticking Now Bar cards",
                    checked = config.timerSyncEnabled,
                    hookCompat = hookCompat,
                    configSwitchKey = SyncConfig.KEY_TIMER_SYNC_ENABLED,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.ToggleTimerSync(checked))
                    },
                )
                CardDivider()
                CompatAwareSwitchPreference(
                    title = "World clock synchronization",
                    summary = "Syncs the Xiaomi Clock city list to the watch's World Clock",
                    checked = config.worldClockSyncEnabled,
                    hookCompat = hookCompat,
                    configSwitchKey = SyncConfig.KEY_WORLD_CLOCK_SYNC_ENABLED,
                    onInspectPackage = onInspectCompatPackage,
                    onCheckedChange = { checked ->
                        onAction(AppUiAction.ToggleWorldClockSync(checked))
                    },
                )
                CardDivider()
            }
            CompatAwareSwitchPreference(
                title = "Calendar enhancement",
                summary = "Unlocks China holiday display and supports dismissing reminders from the watch",
                checked = config.calendarEnhanceEnabled,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_CALENDAR_ENHANCE_ENABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.ToggleCalendarEnhance(checked))
                },
            )
        }
    }
}
