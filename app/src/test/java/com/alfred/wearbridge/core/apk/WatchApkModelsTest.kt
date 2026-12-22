package com.alfred.wearbridge.core.apk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchApkModelsTest {

    @Test
    fun sanitizeFileNameHandlesAsciiSpacesAndUppercaseExt() {
        assertEquals(
            "Wear_App_v1.2.apk",
            WatchApkFileNamePolicy.sanitizeFileName("Wear App v1.2.APK", "com.example.app"),
        )
        assertEquals(
            "demo_tool.apk",
            WatchApkFileNamePolicy.sanitizeFileName("demo tool", "com.example.app"),
        )
    }

    @Test
    fun sanitizeFileNameFallsBackToPackageNameOrDefaultForNonAscii() {
        assertEquals(
            "com.example.watchapp.apk",
            WatchApkFileNamePolicy.sanitizeFileName("中文安装包.apk", "com.example.watchapp"),
        )
        assertEquals(
            "watch_app.apk",
            WatchApkFileNamePolicy.sanitizeFileName("   ", null),
        )
    }

    @Test
    fun sanitizeFileNameStripsPathTraversalAndClampsLength() {
        assertEquals(
            "nested.apk",
            WatchApkFileNamePolicy.sanitizeFileName("../../evil/nested.apk", "com.example.app"),
        )
        assertEquals(
            "win_pkg.apk",
            WatchApkFileNamePolicy.sanitizeFileName("C:\\temp\\win pkg.apk", "com.example.app"),
        )
        val longName = "a".repeat(80) + ".apk"
        val sanitized = WatchApkFileNamePolicy.sanitizeFileName(longName)
        assertTrue(sanitized.endsWith(".apk"))
        assertEquals(52, sanitized.length)
    }

    @Test
    fun channelPathMatcherAndCloseReasonFormatting() {
        assertTrue(
            WatchApkFileNamePolicy.isApplicationPackageChannelPath(
                "/w_module_watchface/channel/application_package/demo.apk",
            ),
        )
        assertFalse(WatchApkFileNamePolicy.isApplicationPackageChannelPath(null))
        assertFalse(WatchApkFileNamePolicy.isApplicationPackageChannelPath(""))
        assertFalse(
            WatchApkFileNamePolicy.isApplicationPackageChannelPath(
                "/w_module_watchface/channel/watchface/demo.apk",
            ),
        )

        assertEquals("Normal shutdown", WatchApkFileNamePolicy.formatChannelCloseReason(0, 0))
        assertEquals("The watch Bluetooth connection has been disconnected", WatchApkFileNamePolicy.formatChannelCloseReason(1, 0))
        assertEquals(
            "Connection timed out (please make sure the watch is online and nearby), error code 13",
            WatchApkFileNamePolicy.formatChannelCloseReason(4, 13),
        )
    }

    @Test
    fun enumFromNameFallbacks() {
        assertEquals(WatchApkTransferMode.AUTO, WatchApkTransferMode.fromName("UNKNOWN"))
        assertEquals(WatchApkTransferMode.BLUETOOTH_ONLY, WatchApkTransferMode.fromName("BLUETOOTH_ONLY"))
        assertEquals(WatchApkPushStage.IDLE, WatchApkPushStage.fromName(null))
        assertEquals(WatchApkPushStage.SENT, WatchApkPushStage.fromName("SENT"))
        assertEquals(WatchApkTransport.UNKNOWN, WatchApkTransport.fromName("INVALID"))
        assertEquals(WatchApkTransport.WIFI_DIRECT, WatchApkTransport.fromName("WIFI_DIRECT"))
    }
}
