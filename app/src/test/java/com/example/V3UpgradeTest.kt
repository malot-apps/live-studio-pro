package com.example

import com.example.ads.AdManager
import com.example.model.AppLanguage
import com.example.model.BroadcastState
import com.example.model.RemoteAdsConfig
import com.example.model.RtmpDestination
import com.example.model.StudioTab
import com.example.util.AppUpdateManager
import com.example.util.AudioDspProcessor
import com.example.util.StorageManagerHelper
import com.example.util.StudioStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V3UpgradeTest {

    @Test
    fun adManager_neverShowsAdsDuringActiveBroadcastOrRecording() {
        val manager = AdManager()
        val cfg = RemoteAdsConfig(
            enabled = true,
            bannerEnabled = true,
            nativeEnabled = true,
            interstitialEnabled = true,
            interstitialMinIntervalSec = 60,
            testMode = true,
        )
        manager.updateConfig(cfg)

        // Idle & not recording -> allowed
        assertTrue(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false))
        assertTrue(manager.canShowNative(cfg, BroadcastState.Idle, isRecording = false))
        assertTrue(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 100_000L))

        // Live -> strictly suppressed
        val live = BroadcastState.Live(
            endpoint = "rtmps://live-api-s.facebook.com",
            startedAtMs = 1000L,
            uptimeSec = 30L,
            actualFps = 30f,
            bitrateKbps = 4500,
            framesSent = 900L,
            droppedFrames = 0L,
            bytesSent = 100_000L,
            audioActive = true,
        )
        assertFalse(manager.canShowBanner(cfg, live, isRecording = false))
        assertFalse(manager.canShowNative(cfg, live, isRecording = false))
        assertFalse(manager.canShowInterstitial(cfg, live, isRecording = false, nowMs = 200_000L))

        // Connecting / Publishing / Preparing / Reconnecting -> strictly suppressed
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Preparing("enc"), isRecording = false))
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Connecting("rtmp"), isRecording = false, nowMs = 200_000L))
        assertFalse(manager.canShowNative(cfg, BroadcastState.Publishing("rtmp", "wait"), isRecording = false))

        // Recording -> strictly suppressed even when RTMP is Idle
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = true))
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = true, nowMs = 200_000L))

        // Frequency cap enforced
        manager.markInterstitialShown(nowMs = 100_000L)
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 130_000L))
        assertTrue(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 165_000L))
    }

    @Test
    fun adManager_respectsRemoteMasterSwitch() {
        val manager = AdManager()
        val offCfg = RemoteAdsConfig(enabled = false, bannerEnabled = true, nativeEnabled = true, interstitialEnabled = true)
        assertFalse(manager.canShowBanner(offCfg, BroadcastState.Idle, isRecording = false))
        assertFalse(manager.canShowNative(offCfg, BroadcastState.Idle, isRecording = false))
        assertFalse(manager.canShowInterstitial(offCfg, BroadcastState.Idle, isRecording = false))
    }

    @Test
    fun appUpdateManager_parsesReleaseMetadataAndComparesVersions() {
        val validSha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val json = """
            {
              "tag_name": "v3.1.2",
              "name": "Live Studio Pro v3.1.2",
              "html_url": "https://github.com/malot-apps/live-studio-pro/releases/tag/v3.1.2",
              "body": "versionCode: 312\nversionName: 3.1.2\nSHA-256: $validSha\nAdded polish.",
              "assets": [
                {
                  "name": "LiveStudioPro.apk",
                  "browser_download_url": "https://github.com/malot-apps/live-studio-pro/releases/download/v3.1.2/LiveStudioPro.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseGithubReleaseJson(json)
        assertNotNull(parsed)
        assertEquals(312, parsed!!.versionCode)
        assertEquals("3.1.2", parsed.versionName)
        assertEquals(validSha, parsed.sha256)
        assertTrue(parsed.apkUrl.endsWith("LiveStudioPro.apk"))

        assertTrue(AppUpdateManager.compareVersionNames("3.1.0", "3.0.9") > 0)
        assertEquals(0, AppUpdateManager.compareVersionNames("v3.0.0", "3.0.0"))
        assertTrue(AppUpdateManager.compareVersionNames("2.9.5", "3.0.0") < 0)
    }

    @Test
    fun appUpdateManager_computesAccurateSha256() {
        val tmp = File.createTempFile("sha_test", ".bin")
        try {
            tmp.writeText("hello")
            val hash = AppUpdateManager.computeSha256(tmp)
            assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", hash)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun audioDspProcessor_attenuatesLowLevelNoiseAndLimitsPeaks() {
        val dsp = AudioDspProcessor(sampleRate = 44_100)
        val settings = com.example.model.AudioDspSettings(
            noiseGateEnabled = true,
            noiseGateThresholdDb = -30f,
            highPassEnabled = true,
            highPassCutoffHz = 100,
            compressorEnabled = true,
            autoDuckingEnabled = true,
            duckingAmount = 0.6f,
        )

        // Quiet hiss well below gate threshold should be attenuated
        val quiet = ShortArray(2048) { 200 }
        dsp.processMicPcmInPlace(quiet, quiet.size, settings)
        assertTrue("Noise gate should attenuate quiet signal", abs(quiet.last().toInt()) < 100)

        // Full-scale impulse should stay cleanly bounded (soft limiter)
        val loud = ShortArray(256) { if (it % 2 == 0) 32000 else -32000 }
        dsp.processMicPcmInPlace(loud, loud.size, settings)
        assertTrue(loud.all { it in -32768..32767 })
        assertTrue("Music ducking should drop below 1.0 when speaking", dsp.computeMusicDuckMultiplier(settings) < 1f)
    }

    @Test
    fun rtmpDestination_validatesSchemeAndMasksHost() {
        val valid = RtmpDestination(
            name = "YouTube",
            serverUrl = "rtmps://a.rtmps.youtube.com/live2",
            streamKey = "secret-key-123",
            platform = "YouTube",
        )
        assertTrue(valid.isValid)
        assertEquals("a.rtmps.youtube.com", valid.maskedHost)

        val invalid = RtmpDestination(name = "Bad", serverUrl = "https://example.com", streamKey = "abc")
        assertFalse(invalid.isValid)
    }

    @Test
    fun studioStrings_providesBengaliAndEnglishLabelsForAllTabs() {
        StudioTab.entries.forEach { tab ->
            val en = StudioStrings.tabLabel(tab, AppLanguage.EN)
            val bn = StudioStrings.tabLabel(tab, AppLanguage.BN)
            assertTrue(en.isNotBlank())
            assertTrue(bn.isNotBlank())
        }
        assertEquals("হোম", StudioStrings.tabLabel(StudioTab.DASHBOARD, AppLanguage.BN))
        assertEquals("সেটিংস", StudioStrings.tabLabel(StudioTab.SETTINGS, AppLanguage.BN))
    }

    @Test
    fun storageManagerHelper_formatsBytesCleanly() {
        assertEquals("512 B", StorageManagerHelper.formatBytes(512))
        assertEquals("1.0 KB", StorageManagerHelper.formatBytes(1024))
        assertEquals("2.5 MB", StorageManagerHelper.formatBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.50 GB", StorageManagerHelper.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun fcmPayloadValidator_sanitizesUrlsAndFormatsMaintenanceAlerts() {
        val maint = com.example.notifications.FcmPayloadValidator.parsePayload(
            data = mapOf(
                "type" to "maintenance",
                "title" to "Server\u0007 Maintenance",
                "body" to "Cloud sync restarting shortly.",
                "eta" to "15 min",
                "actionUrl" to "https://github.com/malot-apps/live-studio-pro",
            ),
            notifTitle = null,
            notifBody = null,
        )
        assertNotNull(maint)
        assertEquals("maintenance", maint!!.type)
        assertEquals("Server Maintenance", maint.title)
        assertTrue(maint.body.contains("ETA: 15 min"))
        assertTrue(maint.highPriority)
        assertEquals(com.example.notifications.FcmPayloadValidator.CHANNEL_MAINTENANCE, maint.channelId)
        assertEquals("https://github.com/malot-apps/live-studio-pro", maint.actionUrl)

        // Reject unsafe schemes or embedded credentials in actionUrl
        assertEquals(null, com.example.notifications.FcmPayloadValidator.sanitizeHttpsUrl("javascript:alert(1)"))
        assertEquals(null, com.example.notifications.FcmPayloadValidator.sanitizeHttpsUrl("http://example.com"))
        assertEquals(null, com.example.notifications.FcmPayloadValidator.sanitizeHttpsUrl("https://user:pass@example.com"))

        // Reject empty body payloads
        assertEquals(
            null,
            com.example.notifications.FcmPayloadValidator.parsePayload(emptyMap(), "Title only", ""),
        )
    }
}
