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
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens

private val SuppressWindowOptions = SyncConfig.SUPPRESS_WINDOW_CHOICES.map { ms ->
    val label = if (ms <= 0L) {
        "No filtering"
    } else {
        "${ms / 1000} seconds"
    }
    ChoiceOption(ms, label)
}

/** Phone -> Watch reverse DND rules, echo suppression window, and clean plugin restart row. */
@Composable
fun PhoneToWatchCard(
    config: SyncConfig,
    canRunRoot: Boolean,
    rootGranted: Boolean,
    onAction: (AppUiAction) -> Unit,
    modifier: Modifier = Modifier,
    hookCompat: HookCompatUiState = HookCompatUiState(),
    onInspectCompatPackage: ((String) -> Unit)? = null,
) {
    val colors = WearBridgeTheme.colors

    Column(modifier = modifier) {
        SectionHeader(title = "Phone to watch")
        Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Sync Do Not Disturb on your phone to your watch",
                summary = if (rootGranted) {
                    "Syncs phone Do Not Disturb changes back to the watch"
                } else {
                    "After first enabling, manually force-stop and reopen the watch plug-in"
                },
                checked = config.phoneDndToWatch,
                hookCompat = hookCompat,
                configSwitchKey = SyncConfig.KEY_PHONE_DND_TO_WATCH,
                onInspectPackage = onInspectCompatPackage,
                onCheckedChange = { checked ->
                    onAction(AppUiAction.UpdateConfig { it.copy(phoneDndToWatch = checked) })
                },
            )
            CardDivider()
            ChoiceChipsRow(
                title = "Echo filter window",
                summary = null,
                options = SuppressWindowOptions,
                selected = config.suppressWindowMs,
                enabled = config.phoneDndToWatch,
                accentColor = colors.primary,
                onSelect = { ms ->
                    onAction(AppUiAction.UpdateConfig { it.copy(suppressWindowMs = ms) })
                },
            )
            if (rootGranted) {
                CardDivider()
                BridgeActionRow(
                    title = "Restart watch plug-in",
                    summary = "Restart the plug-in after enabling reverse sync for the first time",
                    summaryMaxLines = 1,
                    enabled = canRunRoot,
                    onClick = { onAction(AppUiAction.RestartPlugin) },
                )
            }
        }
    }
}
