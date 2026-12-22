package com.alfred.wearbridge.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.config.SyncConfig
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.compat.CompatAwareSwitchPreference
import com.alfred.wearbridge.ui.components.CalloutTone
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.ChoiceChipsRow
import com.alfred.wearbridge.ui.components.ChoiceOption
import com.alfred.wearbridge.ui.components.InlineCallout
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh

private val SuppressWindowOptions = SyncConfig.SUPPRESS_WINDOW_CHOICES.map { ms ->
    ChoiceOption(ms, if (ms <= 0L) "No filtering" else "${ms / 1000} seconds")
}

/** Phone → Watch reverse DND rules, echo suppression window, and plugin restart helper. */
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
        SectionHeader(
            title = "Phone to watch",
            badgeText = if (config.phoneDndToWatch) "Enabled" else "Closed",
            badgeContentColor = if (config.phoneDndToWatch) colors.primary else colors.inkTertiary,
            badgeContainerColor = if (config.phoneDndToWatch) colors.primaryContainer else colors.well,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            CompatAwareSwitchPreference(
                title = "Sync Do Not Disturb on your phone to your watch",
                summary = "When the phone turns Do Not Disturb on and off, the watch automatically follows (and enables \"Sync Do Not Disturb\" on the watch)",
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
                title = "Writeback echo filter duration",
                summary = if (config.suppressWindowMs <= 0L) {
                    "If you do not ignore the writeback, the Do Not Disturb changes caused by this module may be pushed back to the watch again."
                } else {
                    "After this module switches to Do Not Disturb, the reverse pushback is ignored during the window period to avoid echo loops."
                },
                options = SuppressWindowOptions,
                selected = config.suppressWindowMs,
                enabled = config.phoneDndToWatch,
                accentColor = colors.primary,
                onSelect = { ms ->
                    onAction(AppUiAction.UpdateConfig { it.copy(suppressWindowMs = ms) })
                },
            )
            InlineCallout(
                text = if (rootGranted) {
                    "To switch reverse synchronization from off to on, you need to restart the watch plug-in to register for monitoring."
                } else {
                    "Restarting the watch plug-in requires Root permissions, or manually force stopping the plug-in and then opening Galaxy Wearable"
                },
                tone = CalloutTone.WARNING,
                icon = MiuixIcons.Refresh,
                actionLabel = if (rootGranted) "Restart plugin" else null,
                actionEnabled = canRunRoot,
                onAction = { onAction(AppUiAction.RestartPlugin) },
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            )
        }
    }
}
