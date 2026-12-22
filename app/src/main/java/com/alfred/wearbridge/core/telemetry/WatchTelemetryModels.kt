package com.alfred.wearbridge.core.telemetry

import com.alfred.wearbridge.core.config.SyncConfig

/**
 * Samsung `MainBatteryInfo.chargingState` codes verified against
 * `com.samsung.android.companionservice.service.MainBatteryCompanion`.
 */
enum class WatchChargingState(val samsungCode: Int, val label: String) {
    UNKNOWN(-1, "Unknown"),
    CHARGING(2, "Charging"),
    DISCHARGING(3, "Discharging"),
    PROTECTED_FULL(4, "Charging protection reached"),
    FULL(5, "Full"),
    ;

    val isPlugged: Boolean
        get() = this == CHARGING || this == PROTECTED_FULL || this == FULL

    val isFullState: Boolean
        get() = this == PROTECTED_FULL || this == FULL

    companion object {
        fun fromSamsung(code: Int): WatchChargingState =
            entries.firstOrNull { it.samsungCode == code } ?: UNKNOWN

        fun fromName(name: String?): WatchChargingState =
            name?.let { target -> entries.firstOrNull { it.name == target } } ?: UNKNOWN
    }
}

/**
 * Samsung `MainBatteryInfo.connectionType` codes verified against
 * `MainBatteryCompanion` (`CONNECTED_BT = 1`, `CONNECTED_CLOUD = 2`, `DISCONNECTED = 3`).
 */
enum class WatchConnectionType(val samsungCode: Int, val label: String) {
    UNKNOWN(-1, "Unknown"),
    BLUETOOTH(1, "Bluetooth is connected"),
    CLOUD(2, "Cloud connection"),
    DISCONNECTED(3, "Disconnected"),
    ;

    val isConnected: Boolean
        get() = this == BLUETOOTH || this == CLOUD

    companion object {
        fun fromSamsung(code: Int): WatchConnectionType =
            entries.firstOrNull { it.samsungCode == code } ?: UNKNOWN

        fun fromName(name: String?): WatchConnectionType =
            name?.let { target -> entries.firstOrNull { it.name == target } } ?: UNKNOWN
    }
}

/** Snapshot of watch battery, charging, wearing, theater-mode, and connection telemetry. */
data class WatchTelemetryState(
    val batteryLevel: Int = -1,
    val chargingState: WatchChargingState = WatchChargingState.UNKNOWN,
    val remainingTimeMs: Int = -1,
    val remainingTimeInPsmMs: Int = -1,
    val isPsm: Boolean = false,
    val isProtectedFully: Boolean = false,
    val connectionType: WatchConnectionType = WatchConnectionType.UNKNOWN,
    val isWearing: Boolean? = null,
    val wristDetectionEnabled: Boolean? = null,
    val theaterModeEnabled: Boolean? = null,
    val deviceId: String? = null,
    val deviceName: String? = null,
    val nodeId: String? = null,
    val updatedAtMs: Long = 0L,
    val lastDisconnectedAtMs: Long = 0L,
    val lastFullChargeAlertAtMs: Long = 0L,
    val fullChargeAlertedForCycle: Boolean = false,
) {
    val hasBatteryLevel: Boolean
        get() = batteryLevel in 0..100

    val isCharging: Boolean
        get() = chargingState.isPlugged

    val isEffectivelyFull: Boolean
        get() = chargingState.isFullState || isProtectedFully

    val isDisconnected: Boolean
        get() = connectionType == WatchConnectionType.DISCONNECTED

    val effectiveRemainingTimeMs: Int
        get() = if (isPsm && remainingTimeInPsmMs > 0) remainingTimeInPsmMs else remainingTimeMs
}

/** Incoming battery/connection update payload parsed from a hook broadcast. */
data class WatchBatterySample(
    val batteryLevel: Int = -1,
    val chargingState: WatchChargingState = WatchChargingState.UNKNOWN,
    val remainingTimeMs: Int = -1,
    val remainingTimeInPsmMs: Int = -1,
    val isPsm: Boolean? = null,
    val isProtectedFully: Boolean = false,
    val connectionType: WatchConnectionType = WatchConnectionType.UNKNOWN,
    val deviceId: String? = null,
    val deviceName: String? = null,
    val nodeId: String? = null,
)

/** Pure-JVM notification & automation transition produced by [WatchTelemetryPolicy]. */
data class WatchTelemetryTransition(
    val nextState: WatchTelemetryState,
    val showChargingOngoing: Boolean = false,
    val cancelChargingOngoing: Boolean = false,
    val triggerFullChargeAlert: Boolean = false,
    val cancelFullChargeAlert: Boolean = false,
    val triggerDisconnectAlert: Boolean = false,
    val cancelDisconnectAlert: Boolean = false,
    val connectionChangedTo: WatchConnectionType? = null,
    val psmChangedTo: Boolean? = null,
)

/**
 * Pure JVM-testable policy engine for watch battery telemetry, full-charge alerts,
 * disconnection alerts, and HyperOS Focus Notification JSON generation.
 */
object WatchTelemetryPolicy {
    const val DISCONNECT_ALERT_COOLDOWN_MS = 15_000L
    private const val FULL_CHARGE_HYSTERESIS_PERCENT = 5

    fun evaluateBatteryUpdate(
        previous: WatchTelemetryState,
        sample: WatchBatterySample,
        config: SyncConfig,
        nowMs: Long,
    ): WatchTelemetryTransition {
        val nextLevel = when {
            sample.batteryLevel in 0..100 -> sample.batteryLevel
            else -> previous.batteryLevel
        }
        val nextConnection = when {
            sample.connectionType != WatchConnectionType.UNKNOWN -> sample.connectionType
            else -> previous.connectionType
        }
        val nextCharging = when {
            nextConnection == WatchConnectionType.DISCONNECTED -> WatchChargingState.UNKNOWN
            sample.chargingState != WatchChargingState.UNKNOWN -> sample.chargingState
            else -> previous.chargingState
        }
        val nextRemaining = if (sample.remainingTimeMs >= 0) sample.remainingTimeMs else previous.remainingTimeMs
        val nextRemainingPsm = if (sample.remainingTimeInPsmMs >= 0) {
            sample.remainingTimeInPsmMs
        } else {
            previous.remainingTimeInPsmMs
        }
        val nextPsm = sample.isPsm ?: previous.isPsm
        val nextProtectedFull = if (nextCharging == WatchChargingState.DISCHARGING || nextConnection == WatchConnectionType.DISCONNECTED) {
            false
        } else {
            sample.isProtectedFully || nextCharging == WatchChargingState.PROTECTED_FULL
        }

        val threshold = config.watchFullChargeThreshold.coerceIn(
            SyncConfig.MIN_WATCH_FULL_CHARGE_THRESHOLD,
            SyncConfig.MAX_WATCH_FULL_CHARGE_THRESHOLD,
        )

        // Reset the once-per-charge-cycle latch when unplugged or battery drops below hysteresis.
        val cycleReset = nextCharging == WatchChargingState.DISCHARGING ||
            nextConnection == WatchConnectionType.DISCONNECTED ||
            (nextLevel in 0 until (threshold - FULL_CHARGE_HYSTERESIS_PERCENT))

        val alreadyAlerted = if (cycleReset) false else previous.fullChargeAlertedForCycle

        val reachedFull = nextConnection != WatchConnectionType.DISCONNECTED &&
            (nextCharging.isFullState || nextProtectedFull ||
                (nextCharging == WatchChargingState.CHARGING && nextLevel >= threshold))

        val triggerFullAlert = config.watchBatteryTelemetry &&
            config.watchFullChargeAlert &&
            reachedFull &&
            !alreadyAlerted

        val cancelFullAlert = nextCharging == WatchChargingState.DISCHARGING ||
            nextConnection == WatchConnectionType.DISCONNECTED

        val connectionChanged = nextConnection != WatchConnectionType.UNKNOWN &&
            nextConnection != previous.connectionType

        val wasConnected = previous.connectionType.isConnected
        val cooldownElapsed = previous.lastDisconnectedAtMs == 0L ||
            (nowMs - previous.lastDisconnectedAtMs) >= DISCONNECT_ALERT_COOLDOWN_MS

        val triggerDisconnect = config.watchDisconnectAlert &&
            nextConnection == WatchConnectionType.DISCONNECTED &&
            wasConnected &&
            cooldownElapsed

        val cancelDisconnect = nextConnection.isConnected && previous.isDisconnected

        val showCharging = config.watchBatteryTelemetry &&
            nextConnection != WatchConnectionType.DISCONNECTED &&
            nextCharging.isPlugged &&
            nextLevel in 0..100

        val nextState = previous.copy(
            batteryLevel = nextLevel,
            chargingState = nextCharging,
            remainingTimeMs = nextRemaining,
            remainingTimeInPsmMs = nextRemainingPsm,
            isPsm = nextPsm,
            isProtectedFully = nextProtectedFull,
            connectionType = nextConnection,
            deviceId = sample.deviceId?.takeIf { it.isNotBlank() } ?: previous.deviceId,
            deviceName = sample.deviceName?.takeIf { it.isNotBlank() } ?: previous.deviceName,
            nodeId = sample.nodeId?.takeIf { it.isNotBlank() } ?: previous.nodeId,
            updatedAtMs = nowMs,
            lastDisconnectedAtMs = if (triggerDisconnect) nowMs else previous.lastDisconnectedAtMs,
            lastFullChargeAlertAtMs = if (triggerFullAlert) nowMs else previous.lastFullChargeAlertAtMs,
            fullChargeAlertedForCycle = alreadyAlerted || triggerFullAlert,
        )

        val psmChanged = if (sample.isPsm != null && sample.isPsm != previous.isPsm) {
            sample.isPsm
        } else {
            null
        }

        return WatchTelemetryTransition(
            nextState = nextState,
            showChargingOngoing = showCharging,
            cancelChargingOngoing = !showCharging,
            triggerFullChargeAlert = triggerFullAlert,
            cancelFullChargeAlert = cancelFullAlert,
            triggerDisconnectAlert = triggerDisconnect,
            cancelDisconnectAlert = cancelDisconnect,
            connectionChangedTo = if (connectionChanged) nextConnection else null,
            psmChangedTo = psmChanged,
        )
    }

    /** Handles an explicit `/disconnection_alert/message_to_gw` signal from the watch. */
    fun evaluateExplicitDisconnectAlert(
        previous: WatchTelemetryState,
        config: SyncConfig,
        nowMs: Long,
    ): WatchTelemetryTransition {
        val cooldownElapsed = previous.lastDisconnectedAtMs == 0L ||
            (nowMs - previous.lastDisconnectedAtMs) >= DISCONNECT_ALERT_COOLDOWN_MS
        val trigger = config.watchDisconnectAlert && cooldownElapsed
        val nextState = previous.copy(
            connectionType = WatchConnectionType.DISCONNECTED,
            chargingState = WatchChargingState.UNKNOWN,
            isProtectedFully = false,
            updatedAtMs = nowMs,
            lastDisconnectedAtMs = if (trigger) nowMs else previous.lastDisconnectedAtMs,
        )
        return WatchTelemetryTransition(
            nextState = nextState,
            showChargingOngoing = false,
            cancelChargingOngoing = true,
            triggerDisconnectAlert = trigger,
            connectionChangedTo = if (previous.connectionType != WatchConnectionType.DISCONNECTED) {
                WatchConnectionType.DISCONNECTED
            } else {
                null
            },
        )
    }

    /** Formats a positive millisecond duration into concise English text (e.g. "1 hour 25 minutes"). */
    fun formatRemainingDuration(durationMs: Int): String? {
        if (durationMs <= 0) return null
        val totalMinutes = (durationMs / 60_000).coerceAtLeast(1)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val hourLabel = if (hours == 1) "hour" else "hours"
        val minuteLabel = if (minutes == 1) "minute" else "minutes"
        return when {
            hours > 0 && minutes > 0 -> "$hours $hourLabel $minutes $minuteLabel"
            hours > 0 -> "$hours $hourLabel"
            else -> "$minutes $minuteLabel"
        }
    }

    fun buildChargingNotificationCopy(state: WatchTelemetryState): Pair<String, String> {
        val level = state.batteryLevel.coerceIn(0, 100)
        val title = when {
            state.isProtectedFully || state.chargingState == WatchChargingState.PROTECTED_FULL ->
                "Watch charging protection limit reached · $level%"
            state.chargingState == WatchChargingState.FULL || level >= 100 ->
                "Watch is fully charged · $level%"
            else -> "Watch is charging · $level%"
        }
        val parts = ArrayList<String>(3)
        if (!state.isEffectivelyFull) {
            formatRemainingDuration(state.effectiveRemainingTimeMs)?.let { remaining ->
                parts.add("Estimated remaining battery life: $remaining")
            }
        }
        if (state.isPsm) {
            parts.add("Power saving mode is on")
        }
        if (state.connectionType == WatchConnectionType.CLOUD) {
            parts.add("Cloud connection")
        }
        val content = if (parts.isEmpty()) {
            if (state.isEffectivelyFull) "You can take the watch off the charger and wear it" else "Galaxy Watch battery is synchronizing in real time"
        } else {
            parts.joinToString(" · ")
        }
        return title to content
    }

    fun buildFullChargeCopy(state: WatchTelemetryState): Pair<String, String> {
        val level = state.batteryLevel.coerceIn(0, 100)
        val title = if (state.isProtectedFully || state.chargingState == WatchChargingState.PROTECTED_FULL) {
            "The watch has reached the charging protection limit ($level%)"
        } else {
            "The watch is fully charged ($level%)"
        }
        val content = if (state.isPsm) {
            "The battery has been charged to $level% and is still in power saving mode. You can take the watch off the charger"
        } else {
            "The Galaxy Watch battery has reached $level% and is ready to be taken off the charger and worn."
        }
        return title to content
    }

    fun buildDisconnectCopy(state: WatchTelemetryState): Pair<String, String> {
        val title = "The watch Bluetooth connection has been disconnected"
        val content = if (state.hasBatteryLevel) {
            "Galaxy Watch has been disconnected from the phone (battery ${state.batteryLevel}% before disconnection)"
        } else {
            "Galaxy Watch has been disconnected from your phone, please check if your watch is with you"
        }
        return title to content
    }

    /**
     * Builds the Xiaomi HyperOS Focus Notification (`miui.focus.param`) JSON payload for live
     * watch charging/battery status. Pure-JVM string construction avoids Android `org.json` stubs.
     */
    fun buildHyperOsFocusPayload(state: WatchTelemetryState): String {
        val level = state.batteryLevel.coerceIn(0, 100)
        val (title, content) = buildChargingNotificationCopy(state)
        val shortLabel = if (state.isEffectivelyFull) "Fully charged $level%" else "Charge $level%"
        val accentHex = if (state.isEffectivelyFull) "#FF2E7D32" else "#FF0D84FF"
        return buildString {
            append("{\"param_v2\":{")
            append("\"business\":\"wearbridge_watch_battery\",")
            append("\"ticker\":\"").append(escapeJson(shortLabel)).append("\",")
            append("\"enableFloat\":false,")
            append("\"updatable\":true,")
            append("\"baseInfo\":{")
            append("\"type\":1,")
            append("\"title\":\"").append(escapeJson(title)).append("\",")
            append("\"content\":\"").append(escapeJson(content)).append("\",")
            append("\"colorTitle\":\"").append(accentHex).append("\"")
            append("},")
            append("\"progressInfo\":{")
            append("\"progress\":").append(level).append(",")
            append("\"colorProgress\":\"").append(accentHex).append("\"")
            append("},")
            append("\"param_island\":{")
            append("\"islandProperty\":1,")
            append("\"highlightColor\":\"").append(accentHex).append("\",")
            append("\"smallIslandArea\":{")
            append("\"combinePicInfo\":{\"title\":\"").append(escapeJson("$level%")).append("\"}")
            append("},")
            append("\"bigIslandArea\":{")
            append("\"imageTextInfoLeft\":{\"textInfo\":{\"title\":\"").append(escapeJson("Galaxy Watch")).append("\"}},")
            append("\"sameWidthDigitInfo\":{\"digit\":\"").append(level).append("%\",\"content\":\"")
                .append(escapeJson(if (state.isEffectivelyFull) "Full" else "Charging")).append("\"}")
            append("}")
            append("}")
            append("}}")
        }
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }
}
