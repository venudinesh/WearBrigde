package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.DndLevel
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.BridgeSwitchRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme

private val DndLevelOptions = DndLevel.entries.map { ChoiceOption(it, it.label) }

private val OffDelayOptions = SyncConfig.OFF_DELAY_CHOICES.map { ms ->
    val label = when {
        ms == 0L -> "immediately"
        ms % 1000L == 0L -> "${ms / 1000} seconds"
        else -> "${ms / 1000.0} seconds"
    }
    ChoiceOption(ms, label)
}

/** Watch -> Phone sync rules: triggers, DND level, off-delay debounce, and restore guard. */
@Composable
fun WatchToPhoneCard(
    config: SyncConfig,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
) {
    val colors = WearBridgeTheme.colors
    val active = config.anyWatchToPhone

    Column(modifier = modifier) {
        SectionHeader(
            title = "watch to phone",
            badgeText = if (active) "Enabled" else "Closed",
            badgeContentColor = if (active) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (active) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Sleep mode sync do not disturb",
                summary = "When the watch enters sleep mode, the phone automatically turns on Do Not Disturb",
                checked = config.sleepToDnd,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_SLEEP_TO_DND,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(sleepToDnd = checked) })
                },
            )
            CardDivider()
            CompatAwareSwitchPreference(
                title = "Synchronize Do Not Disturb watch to mobile phone",
                summary = "When you manually turn Do Not Disturb on and off on your watch, your phone follows the switch.",
                checked = config.watchDndToDnd,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_WATCH_DND_TO_DND,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(watchDndToDnd = checked) })
                },
            )
            CardDivider()
            ChoiceChipsRow(
                title = "Do not disturb level on mobile phone",
                summary = "The Do Not Disturb intensity entered by the phone when synchronization is turned on",
                options = DndLevelOptions,
                selected = config.dndLevel,
                enabled = active,
                accentColor = colors.primary,
                onSelect = { level ->
                    onAction(AppUiAction.UpdateConfig { it.copy(dndLevel = level) })
                },
            )
            CardDivider()
            ChoiceChipsRow(
                title = "Exit anti-shake delay",
                summary = "After the watch exits sleep, wait for a while and then turn off Do Not Disturb to avoid status jitters and interruptions.",
                options = OffDelayOptions,
                selected = config.offDelayMs,
                enabled = active,
                accentColor = colors.primary,
                onSelect = { ms ->
                    onAction(AppUiAction.UpdateConfig { it.copy(offDelayMs = ms) })
                },
            )
            CardDivider()
            BridgeSwitchRow(
                title = "Only turn off the Do Not Disturb enabled by this module",
                summary = if (config.onlyRestoreOwn) {
                    "Do Not Disturb that has been manually turned on before going to sleep or has been modified during sleep remains unchanged."
                } else {
                    "Always turn off Do Not Disturb when the watch wakes up"
                },
                checked = config.onlyRestoreOwn,
                enabled = active,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(onlyRestoreOwn = checked) })
                },
            )
        }
    }
}
