package com.alfred.wearbridge.ui.dashboard

import android.app.NotificationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.compat.HookAvailabilityState
import com.alfred.wearbridge.core.compat.WearBridgeHookCatalog
import com.alfred.wearbridge.core.compat.adaptation.AppAdaptationState
import com.alfred.wearbridge.core.telemetry.WatchConnectionType
import com.alfred.wearbridge.core.telemetry.WatchTelemetryPolicy
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.WatchBatteryGauge
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Info

/**
 * Clean, spacious Watch Overview Hero Card:
 * - Upper zone (taps -> Watch Telemetry): watch device title, single-line connection/wearing/charging
 *   subtitle with a semantic status dot, and a crisp right-aligned [WatchBatteryGauge].
 * - Optional inline crimson alert strip ONLY when a Hook circuit breaker trips.
  * - Lower zone: flat 3-column typographic status strip (`Watch mode`, `Phone DND`, `Environment ready`)
 *   separated by hairline dividers, zero nested boxes-inside-boxes.
 */
@Composable
fun BridgeHeroCard(
    state: AppUiState,
    onOpenSetup: () -> Unit,
    onOpenWatchTelemetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCompat: () -> Unit = {},
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val report = state.environment.report
    val status = state.syncStatus
    val config = state.config
    val effective = state.effectiveConfig
    val ka = state.keepAlive
    val telemetry = state.watchTelemetry

    val dndPillarActive = (config.syncEnabled && (config.anyWatchToPhone || config.phoneDndToWatch || config.theaterModeSync)) ||
        config.wearingAutoMutePhone
    val alarmPillarActive = effective.alarmSync ||
        effective.timerSyncEnabled ||
        effective.worldClockSyncEnabled ||
        config.calendarEnhanceEnabled
    val healthPillarActive = effective.miHealthSync
    val unlockPillarActive = state.enabledUnlockCount > 0 ||
        config.voiceRecorderEnhanceEnabled ||
        config.cameraControllerEnabled
    val keepAlivePillarActive = (ka.config.enabled && state.isRootGranted) ||
        config.wifiConfigSyncEnabled ||
        config.watchBatteryTelemetry
    val activePillars = listOf(
        dndPillarActive,
        alarmPillarActive,
        healthPillarActive,
        unlockPillarActive,
        keepAlivePillarActive,
    ).count { it }

    val visualState = when {
        !state.isChecked -> BridgeVisualState.CHECKING
        !state.isModuleActive || !report.requiredOk -> BridgeVisualState.INACTIVE
        activePillars == 0 -> BridgeVisualState.PAUSED
        else -> BridgeVisualState.ACTIVE
    }

    val watchTitle = when {
        !telemetry.deviceName.isNullOrBlank() && state.isModuleActive -> telemetry.deviceName
        visualState == BridgeVisualState.CHECKING -> "Checking runtime environment"
        !state.isModuleActive -> "Module not active yet"
        else -> "Galaxy Watch"
    }

    val remainingDuration = WatchTelemetryPolicy.formatRemainingDuration(telemetry.effectiveRemainingTimeMs)
    val wearingHint = when (telemetry.isWearing) {
        true -> "Already worn"
        false -> "Not wearing"
        null -> null
    }
    val chargingHint = when {
        telemetry.isEffectivelyFull -> "Full"
        telemetry.isCharging && remainingDuration != null -> "Charging · full in ~$remainingDuration"
        telemetry.isCharging -> "Charging"
        telemetry.hasBatteryLevel && remainingDuration != null -> "Estimated runtime $remainingDuration"
        else -> null
    }

    val statusDotColor = when {
        !state.isChecked -> colors.inkTertiary
        !state.isModuleActive || telemetry.connectionType == WatchConnectionType.DISCONNECTED -> colors.danger
        !report.requiredOk || activePillars == 0 -> colors.warning
        telemetry.connectionType == WatchConnectionType.CLOUD -> colors.teal
        else -> colors.success
    }

    val statusLine = when {
        !state.isChecked -> "Reading module and permission state…"
        !state.isModuleActive -> "Enable the module in LSPosed and restart the phone"
        telemetry.connectionType == WatchConnectionType.DISCONNECTED -> "Bluetooth disconnected"
        !report.requiredOk -> "Some required permissions need setup; tap an environment item below to fix"
        else -> {
            val connLabel = when (telemetry.connectionType) {
                WatchConnectionType.BLUETOOTH -> "Bluetooth is connected"
                WatchConnectionType.CLOUD -> "Remote cloud connection"
                WatchConnectionType.DISCONNECTED -> "Bluetooth disconnected"
                WatchConnectionType.UNKNOWN -> if (activePillars > 0) "Bridge running" else "Features paused"
            }
            buildList {
                add(connLabel)
                if (chargingHint != null) {
                    add(chargingHint)
                } else if (wearingHint != null) {
                    add(wearingHint)
                }
            }.joinToString(" · ")
        }
    }

    val watchSleeping = status.watchBedtimeState == true
    val watchDndOn = status.watchDndState == true
    val phoneDndOn = report.dndFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
        report.dndFilter != 0

    val watchModeValue = when {
        telemetry.theaterModeEnabled == true -> "Cinema mode"
        watchSleeping -> "sleeping"
        watchDndOn -> "Do not disturb enabled"
        telemetry.isPsm -> "power saving mode"
        else -> "Normal"
    }
    val watchModeColor = when {
        watchSleeping || watchDndOn || telemetry.theaterModeEnabled == true -> colors.primary
        telemetry.isPsm -> colors.warning
        else -> colors.inkPrimary
    }

    val phoneDndValue = dndFilterShortLabel(report.dndFilter)
    val batteryLevel: Int? = if (telemetry.hasBatteryLevel) {
        telemetry.batteryLevel.coerceIn(0, 100)
    } else {
        null
    }

    val adaptation = state.adaptationState
    val compatAlertLabel = if (adaptation != null) {
        val visible = adaptation.visibleEvaluations
        val circuitCount = visible.count { it.state == AppAdaptationState.RUNTIME_CIRCUIT_OPEN }
        val incompCount = visible.count {
            it.state == AppAdaptationState.INCOMPATIBLE_BYTECODE ||
                it.state == AppAdaptationState.INCOMPATIBLE_VERSION
        }
        val missingReqCount = visible.count { it.state == AppAdaptationState.NOT_INSTALLED_REQUIRED }
        when {
            circuitCount > 0 -> "$circuitCount Hook units tripped; tap to troubleshoot"
            incompCount > 0 -> "$incompCount apps incompatible by version or bytecode; tap to view"
            missingReqCount > 0 -> "Missing $missingReqCount required apps; tap to view supported ranges"
            else -> null
        }
    } else {
        val enabledAutoDisabledCount = state.hookCompat.features.values.count { feat ->
            val enabled = WearBridgeHookCatalog.isSwitchEnabled(feat.configSwitchKey, config)
            enabled && (
                feat.summary.state == HookAvailabilityState.INCOMPATIBLE_STATIC ||
                    feat.summary.state == HookAvailabilityState.RUNTIME_FAILED
                )
        }
        val enabledRuntimeFailedCount = state.hookCompat.features.values.count { feat ->
            val enabled = WearBridgeHookCatalog.isSwitchEnabled(feat.configSwitchKey, config)
            enabled && feat.summary.state == HookAvailabilityState.RUNTIME_FAILED
        }
        when {
            enabledRuntimeFailedCount > 0 -> "$enabledRuntimeFailedCount Hook units tripped; tap to troubleshoot"
            enabledAutoDisabledCount > 0 -> "$enabledAutoDisabledCount enabled features are automatically disabled due to version changes"
            state.hookCompat.totalRuntimeFailedUnits > 0 -> "${state.hookCompat.totalRuntimeFailedUnits} Hook units tripped; tap to troubleshoot"
            state.hookCompat.totalAutoDisabledUnits > 0 -> "${state.hookCompat.totalAutoDisabledUnits} hooks were automatically disabled, click to view"
            else -> null
        }
    }

    val needsFix = state.isChecked && !report.requiredOk
    val hasCriticalState = (state.isChecked && !state.isModuleActive) ||
        compatAlertLabel != null ||
        telemetry.isDisconnected

    val cardBorderColor = when {
        hasCriticalState -> colors.danger.copy(alpha = if (colors.isDark) 0.34f else 0.24f)
        needsFix -> colors.warning.copy(alpha = if (colors.isDark) 0.32f else 0.22f)
        else -> Color.Transparent
    }

    val readinessValue = when {
        !state.isChecked -> "Under inspection"
        report.allOk -> "${report.readyCount}/${report.totalCount} ready"
        !report.requiredOk -> "${report.readyCount}/${report.totalCount} to fix"
        else -> "${report.readyCount}/${report.totalCount} optimizable"
    }
    val readinessColor = when {
        !state.isChecked -> colors.inkSecondary
        !report.requiredOk -> colors.danger
        !report.allOk -> colors.warning
        else -> colors.inkPrimary
    }

    SurfaceCard(
        modifier = modifier,
        cornerRadius = WearBridgeTokens.HeroRadius,
        containerColor = colors.card,
        borderColor = cardBorderColor,
    ) {
        // Upper Watch Overview Zone (taps into Watch Telemetry)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = "View watch battery and status telemetry",
                    onClick = onOpenWatchTelemetry,
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = watchTitle,
                    style = type.heroTitle,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(statusDotColor, CircleShape),
                    )
                    Text(
                        text = statusLine,
                        style = type.cardSummary,
                        color = if (!state.isModuleActive && state.isChecked) {
                            colors.danger
                        } else {
                            colors.inkSecondary
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            WatchBatteryGauge(
                level = batteryLevel,
                isCharging = telemetry.isCharging,
                isFull = telemetry.isEffectivelyFull,
                isPowerSave = telemetry.isPsm,
                isDisconnected = telemetry.isDisconnected,
                subLabel = "",
                size = 72.dp,
                strokeWidth = 6.5.dp,
            )
        }

        // Optional inline alert strip ONLY when a Hook circuit breaker trips
        if (compatAlertLabel != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .heightIn(min = 42.dp)
                    .clip(WearBridgeTokens.WellShape)
                    .background(colors.dangerContainer)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Troubleshoot Hook compatibility issues",
                        onClick = onOpenCompat,
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = MiuixIcons.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.danger,
                )
                Text(
                    text = compatAlertLabel,
                    modifier = Modifier.weight(1f),
                    style = type.label.copy(fontWeight = FontWeight.Medium),
                    color = colors.onDangerContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = colors.danger,
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = WearBridgeTokens.DividerThickness,
            color = colors.divider,
        )

        // Lower 3-Column Typographic Metric Strip (no nested boxes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroMetricCell(
                label = "Watch mode",
                value = watchModeValue,
                valueColor = watchModeColor,
                onClick = onOpenWatchTelemetry,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(WearBridgeTokens.DividerThickness)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp)
                    .background(colors.divider),
            )
            HeroMetricCell(
                label = "Phone DND",
                value = phoneDndValue,
                valueColor = if (phoneDndOn) colors.primary else colors.inkPrimary,
                onClick = onOpenWatchTelemetry,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(WearBridgeTokens.DividerThickness)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp)
                    .background(colors.divider),
            )
            HeroMetricCell(
                label = "Runtime environment",
                value = readinessValue,
                valueColor = readinessColor,
                onClick = onOpenSetup,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = type.caption,
            color = colors.inkTertiary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = type.label.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private enum class BridgeVisualState {
    ACTIVE,
    PAUSED,
    INACTIVE,
    CHECKING,
}

fun dndFilterShortLabel(filter: Int): String {
    return when (filter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> "Closed"
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority only"
        NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Alarm clock only"
        NotificationManager.INTERRUPTION_FILTER_NONE -> "completely silent"
        else -> "Unknown"
    }
}
