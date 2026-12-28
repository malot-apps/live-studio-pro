package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.StudioPreferencesRepository
import com.example.model.AppThemeMode
import com.example.model.BroadcastState
import com.example.model.DeviceEncoderCapabilities
import com.example.model.ExperienceMode
import com.example.model.LogLevel
import com.example.model.NetworkHealth
import com.example.model.OutputResolution
import com.example.model.ResolutionCapability
import com.example.model.RtmpSettings
import com.example.model.StreamSessionRecord
import com.example.model.StudioSubTab
import com.example.model.StudioTab
import com.example.model.VideoCodec
import com.example.model.WorkspaceDensity
import com.example.ui.theme.DarkStudioPalette
import com.example.ui.theme.LightStudioPalette
import com.example.util.StudioAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformUpgradeTest {

    private fun sampleCapabilities(
        maxTier: OutputResolution = OutputResolution.P1080,
        h265Available: Boolean = true,
        ramMb: Long = 6144L,
    ): DeviceEncoderCapabilities {
        val tiers = OutputResolution.entries.map { res ->
            val supported = res.shortEdgePx <= maxTier.shortEdgePx
            ResolutionCapability(
                resolution = res,
                dimensions = res.resolveDimensions(com.example.model.OutputFormat.LANDSCAPE_16_9),
                supported = supported,
                hardwareBacked = supported,
                supportedFps = if (supported) listOf(24, 30, 60) else emptyList(),
                maxBitrateKbps = when (res) {
                    OutputResolution.P360 -> 2000
                    OutputResolution.P480 -> 3000
                    OutputResolution.P720 -> 6000
                    OutputResolution.P1080 -> 10000
                    OutputResolution.P1440 -> 16000
                    OutputResolution.P2160 -> 25000
                },
                reason = if (supported) "" else "Not supported on test profile",
            )
        }
        return DeviceEncoderCapabilities(
            totalMemoryMb = ramMb,
            h264Available = true,
            h264Hardware = true,
            h265Available = h265Available,
            h265Hardware = h265Available,
            resolutionCapabilities = tiers,
        )
    }

    @Test
    fun navigationAndPlatformEnums_haveUniqueLabelsAndLookups() {
        assertEquals(6, StudioTab.entries.size)
        assertEquals(
            listOf("Home", "Studio", "Sources", "Scenes", "Stats", "Settings"),
            StudioTab.entries.map { it.shortLabel },
        )
        assertEquals(3, StudioSubTab.entries.size)
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromId("light"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromId("system"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromId("unknown"))

        assertEquals(ExperienceMode.ADVANCED, ExperienceMode.fromId("advanced"))
        assertEquals(ExperienceMode.BEGINNER, ExperienceMode.fromId("fallback"))

        assertEquals(WorkspaceDensity.COMPACT, WorkspaceDensity.fromId("compact"))
        assertEquals(WorkspaceDensity.EXPANDED, WorkspaceDensity.fromId("expanded"))
        assertTrue(WorkspaceDensity.COMPACT.previewWeight < WorkspaceDensity.BALANCED.previewWeight)
        assertTrue(WorkspaceDensity.BALANCED.previewWeight < WorkspaceDensity.EXPANDED.previewWeight)
    }

    @Test
    fun palettes_distinguishDarkAndLightThemes() {
        assertTrue(DarkStudioPalette.isDark)
        assertFalse(LightStudioPalette.isDark)
        assertNotEquals(DarkStudioPalette.bg, LightStudioPalette.bg)
        assertNotEquals(DarkStudioPalette.textPrimary, LightStudioPalette.textPrimary)
        assertNotEquals(DarkStudioPalette.surface, LightStudioPalette.surface)
    }

    @Test
    fun recommendSettings_adaptsToNetworkAndFacebookCompatibility() {
        val caps = sampleCapabilities(maxTier = OutputResolution.P2160, h265Available = true, ramMb = 8192L)

        // Offline -> conservative 480p estimate
        val offlineRec = StudioAdvisor.recommendSettings(
            capabilities = caps,
            networkHealth = NetworkHealth(isConnected = false),
            preferFacebookCompatibility = true,
        )
        assertEquals(OutputResolution.P480, offlineRec.resolution)
        assertEquals(VideoCodec.H264, offlineRec.codec)
        assertEquals("Offline Estimate", offlineRec.confidenceLabel)

        // Very low uplink -> 360p H.264
        val lowRec = StudioAdvisor.recommendSettings(
            capabilities = caps,
            networkHealth = NetworkHealth(isConnected = true, upstreamKbps = 1200),
            preferFacebookCompatibility = true,
        )
        assertEquals(OutputResolution.P360, lowRec.resolution)
        assertTrue(lowRec.bitrateKbps <= 1000)

        // Strong link + Facebook compatibility -> sticks to H.264 1080p for stability
        val fbStrong = StudioAdvisor.recommendSettings(
            capabilities = caps,
            networkHealth = NetworkHealth(isConnected = true, upstreamKbps = 20_000),
            preferFacebookCompatibility = true,
        )
        assertEquals(OutputResolution.P1080, fbStrong.resolution)
        assertEquals(VideoCodec.H264, fbStrong.codec)

        // Strong link + custom server -> unlocks 1440p + H.265
        val customStrong = StudioAdvisor.recommendSettings(
            capabilities = caps,
            networkHealth = NetworkHealth(isConnected = true, upstreamKbps = 20_000),
            preferFacebookCompatibility = false,
        )
        assertEquals(OutputResolution.P1440, customStrong.resolution)
        assertEquals(VideoCodec.H265, customStrong.codec)
    }

    @Test
    fun diagnoseNetworkRecovery_surfacesSpecificActionableAdvice() {
        val offline = StudioAdvisor.diagnoseNetworkRecovery(
            networkHealth = NetworkHealth(isConnected = false),
            rtmpSettings = RtmpSettings(),
            broadcastState = BroadcastState.Idle,
        )
        assertTrue(offline.any { it.severity == LogLevel.ERROR && it.title.contains("Offline", ignoreCase = true) || it.title.contains("No Active Internet", ignoreCase = true) })
        assertTrue(offline.any { it.targetTab == StudioTab.SETTINGS && it.title.contains("RTMP", ignoreCase = true) })

        val fbHevc = StudioAdvisor.diagnoseNetworkRecovery(
            networkHealth = NetworkHealth(isConnected = true, isMetered = true, upstreamKbps = 2000),
            rtmpSettings = RtmpSettings(
                serverUrl = "rtmps://live-api-s.facebook.com:443/rtmp/",
                streamKey = "FB-test-key",
                videoCodec = VideoCodec.H265,
                videoBitrateKbps = 4500,
            ),
            broadcastState = BroadcastState.Error(
                summary = "Rejected (BadName)",
                details = "stream key rejected",
            ),
        )
        assertTrue(fbHevc.any { it.title.contains("Metered") })
        assertTrue(fbHevc.any { it.title.contains("Bitrate Exceeds") })
        assertTrue(fbHevc.any { it.title.contains("Codec Compatibility") })
        assertTrue(fbHevc.any { it.targetTab == StudioTab.ANALYTICS && it.explanation.contains("Stream Key") })

        val healthy = StudioAdvisor.diagnoseNetworkRecovery(
            networkHealth = NetworkHealth(isConnected = true, isMetered = false, upstreamKbps = 15_000),
            rtmpSettings = RtmpSettings(
                serverUrl = "rtmps://live-api-s.facebook.com:443/rtmp/",
                streamKey = "valid-key-1234",
                videoCodec = VideoCodec.H264,
                videoBitrateKbps = 3500,
            ),
            broadcastState = BroadcastState.Idle,
        )
        assertEquals(1, healthy.size)
        assertEquals(LogLevel.OK, healthy.first().severity)
    }

    @Test
    fun filterSettings_respectsModeAndSearchQueries() {
        val beginnerDefault = StudioAdvisor.filterSettings("", isAdvanced = false)
        val advancedDefault = StudioAdvisor.filterSettings("", isAdvanced = true)
        assertTrue(advancedDefault.size > beginnerDefault.size)
        assertFalse(beginnerDefault.any { it.advancedOnly })

        val themeMatches = StudioAdvisor.filterSettings("theme", isAdvanced = false)
        assertTrue(themeMatches.any { it.id == "appearance" })

        val bitrateMatches = StudioAdvisor.filterSettings("bitrate", isAdvanced = false)
        assertTrue(bitrateMatches.any { it.id == "rate_control" })

        val uhdMatches = StudioAdvisor.filterSettings("4k", isAdvanced = false)
        assertTrue(uhdMatches.any { it.id == "encoder" })
        assertTrue(uhdMatches.any { it.id == "capabilities" })
    }

    @Test
    fun summarizeSessions_andExtractSafeHost_workAccurately() {
        val empty = StudioAdvisor.summarizeSessions(emptyList())
        assertEquals(0, empty.totalSessions)
        assertEquals(0L, empty.totalDurationSec)

        val records = listOf(
            StreamSessionRecord(
                id = "s1",
                startedAtMs = 1000L,
                durationSec = 120L,
                endpointHost = "live-api-s.facebook.com",
                resolutionLabel = "720p HD",
                fps = 30,
                codecLabel = "H.264",
                avgBitrateKbps = 3000,
                totalBytesSent = 45_000_000L,
                droppedFrames = 2L,
                status = "COMPLETED",
            ),
            StreamSessionRecord(
                id = "s2",
                startedAtMs = 2000L,
                durationSec = 180L,
                endpointHost = "live-api-s.facebook.com",
                resolutionLabel = "1080p Full HD",
                fps = 60,
                codecLabel = "H.264",
                avgBitrateKbps = 5000,
                totalBytesSent = 90_000_000L,
                droppedFrames = 4L,
                status = "ERROR",
                errorSummary = "Timeout",
            ),
        )
        val agg = StudioAdvisor.summarizeSessions(records)
        assertEquals(2, agg.totalSessions)
        assertEquals(300L, agg.totalDurationSec)
        assertEquals(4000, agg.avgBitrateKbps)
        assertEquals(6L, agg.totalDroppedFrames)
        assertEquals(135_000_000L, agg.totalBytesSent)

        assertEquals(
            "live-api-s.facebook.com",
            StudioAdvisor.extractSafeEndpointHost("rtmps://live-api-s.facebook.com:443/rtmp/"),
        )
        assertEquals("custom-rtmp", StudioAdvisor.extractSafeEndpointHost("not a valid url"))
    }

    @Test
    fun sessionHistoryJson_roundTripsCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = StudioPreferencesRepository(app)
        val original = listOf(
            StreamSessionRecord(
                id = "rec-1",
                startedAtMs = 1700000000000L,
                durationSec = 95L,
                endpointHost = "live-api-s.facebook.com",
                resolutionLabel = "720p HD",
                fps = 30,
                codecLabel = "H.264",
                avgBitrateKbps = 3400,
                totalBytesSent = 12_345_678L,
                droppedFrames = 1L,
                status = "COMPLETED",
                errorSummary = "",
            ),
        )
        val json = repo.encodeSessionHistory(original)
        val decoded = repo.decodeSessionHistory(json)
        assertEquals(1, decoded.size)
        assertEquals(original.first(), decoded.first())
    }
}
