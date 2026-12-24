package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

private val DndLevelOptions = DndLevel.entries.map { level ->
    ChoiceOption(level, level.label)
}

private val OffDelayOptions = SyncConfig.OFF_DELAY_CHOICES.map { ms ->
    val label = when {
        ms == 0L -> "Restore immediately"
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
        SectionHeader(title = "watch to phone")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Sleep mode sync do not disturb",
                summary = "Automatically turns on phone Do Not Disturb when the watch enters sleep mode",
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
                summary = "Syncs to the phone when Do Not Disturb is turned on manually on the watch",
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
                summary = null,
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
                summary = null,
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
                title = "Only restore Do Not Disturb enabled by this module",
                summary = "Avoids accidentally turning off Do Not Disturb turned on manually on the phone",
                checked = config.onlyRestoreOwn,
                enabled = active,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(onlyRestoreOwn = checked) })
                },
            )
        }
    }
}
