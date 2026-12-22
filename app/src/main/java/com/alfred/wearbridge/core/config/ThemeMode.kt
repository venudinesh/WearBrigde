package com.alfred.wearbridge.core.config

/**
 * App appearance mode. Integer preference values match legacy storage (0..3) for seamless upgrades.
 */
enum class ThemeMode(val prefValue: Int, val label: String) {
    SYSTEM(0, "Follow the system"),
    LIGHT(1, "light color"),
    DARK(2, "Dark"),
    MONET(3, "Dynamic color selection"),
    ;

    companion object {
        fun fromPrefValue(value: Int): ThemeMode =
            entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}
