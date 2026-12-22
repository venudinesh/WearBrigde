package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme

/**
 * Extended Clock & Calendar bridge card:
 * - Bidirectional Timer sync (Xiaomi DeskClock <-> Galaxy Watch Timer)
 * - World Clock city list sync
 * - Calendar enhancement (China holidays, incremental & cross-device reminder dismissal)
 */
@Composable
fun ClockCalendarCard(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
) {
    val colors = WearBridgeTheme.colors
    val enabledCount = listOf(
        config.timerSyncEnabled,
        config.worldClockSyncEnabled,
        config.calendarEnhanceEnabled,
    ).count { it }

    Column(modifier = modifier) {
        SectionHeader(
            title = "Countdown, World Clock and Calendar",
            subtitle = "Extended two-way clock synchronization and enhanced watch calendar localization",
            badgeText = "$enabledCount/3",
            badgeContentColor = if (enabledCount > 0) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (enabledCount > 0) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Countdown two-way sync",
                summary = "Xiaomi clock starts the countdown and synchronizes the real-time countdown card to the watch (supports watch pause/resume/cancel), and automatically switches the watch's native full-screen ring and close/recount when the time is up.",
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
                summary = "Automatically synchronize the world clock city list in Xiaomi Clock to the watch \"World Clock\"",
                checked = config.worldClockSyncEnabled,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_WORLD_CLOCK_SYNC_ENABLED,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.ToggleWorldClockSync(checked))
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Calendar enhancement (Chinese holidays & reminder removal)",
                summary = "Unlock watch calendar Chinese holiday display, incremental synchronization and cross-end reminder elimination",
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
