package com.example

import com.example.model.BroadcastDiagnostics
import com.example.model.ConnectionStage
import com.example.model.MediaStage
import com.example.model.OutputFormat
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.PublishStage
import com.example.model.RtmpSettings
import com.example.model.StreamPreset
import com.example.util.HlsUrlValidator
import com.example.util.PlaylistController
import com.example.util.TrackEndAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVideoAndHlsTest {

    @Test
    fun hlsValidatorAcceptsValidHttpsM3u8() {
        val result = HlsUrlValidator.validate("https://cdn.example.com/live/master.m3u8?token=abc")
        assertTrue(result.isValid)
        assertNull(result.error)
        assertNull(result.warning)
        assertEquals("https://cdn.example.com/live/master.m3u8?token=abc", result.normalizedUrl)
    }

    @Test
    fun hlsValidatorWarnsOnHttpAndNonM3u8Extension() {
        val http = HlsUrlValidator.validate("http://example.com/live/stream.m3u8")
        assertTrue(http.isValid)
        assertNotNull(http.warning)
        assertTrue(http.warning!!.contains("HTTPS", ignoreCase = true))

        val noExt = HlsUrlValidator.validate("https://example.com/live/channel")
        assertTrue(noExt.isValid)
        assertNotNull(noExt.warning)
        assertTrue(noExt.warning!!.contains(".m3u8", ignoreCase = true))
    }

    @Test
    fun hlsValidatorRejectsBlankAndUnsupportedSchemes() {
        assertFalse(HlsUrlValidator.validate("   ").isValid)
        assertFalse(HlsUrlValidator.validate("rtmp://live.example.com/app/key").isValid)
        assertFalse(HlsUrlValidator.validate("file:///sdcard/video.m3u8").isValid)
        assertFalse(HlsUrlValidator.validate("not a url").isValid)
    }

    @Test
    fun playlistControllerHonorsStopLoopAndNextModes() {
        // Stop-at-End always gracefully closes stream
        assertEquals(
            TrackEndAction.StopStream,
            PlaylistController.resolveTrackEnd(0, 3, PlaybackEndMode.STOP_AT_END),
        )
        assertEquals(
            TrackEndAction.StopStream,
            PlaylistController.resolveTrackEnd(2, 3, PlaybackEndMode.STOP_AT_END),
        )

        // Loop repeats current item indefinitely
        assertEquals(
            TrackEndAction.LoopCurrent,
            PlaylistController.resolveTrackEnd(1, 3, PlaybackEndMode.LOOP),
        )

        // Next Track advances until last item, then stops cleanly
        assertEquals(
            TrackEndAction.PlayIndex(1),
            PlaylistController.resolveTrackEnd(0, 3, PlaybackEndMode.NEXT_IN_PLAYLIST),
        )
        assertEquals(
            TrackEndAction.PlayIndex(2),
            PlaylistController.resolveTrackEnd(1, 3, PlaybackEndMode.NEXT_IN_PLAYLIST),
        )
        assertEquals(
            TrackEndAction.StopStream,
            PlaylistController.resolveTrackEnd(2, 3, PlaybackEndMode.NEXT_IN_PLAYLIST),
        )

        // Empty playlist always stops safely
        assertEquals(
            TrackEndAction.StopStream,
            PlaylistController.resolveTrackEnd(0, 0, PlaybackEndMode.LOOP),
        )
    }

    @Test
    fun playlistControllerMovesAndNavigatesItemsSafely() {
        val items = listOf(
            PlaylistVideoItem(id = "a", uriString = "content://a", title = "A"),
            PlaylistVideoItem(id = "b", uriString = "content://b", title = "B"),
            PlaylistVideoItem(id = "c", uriString = "content://c", title = "C"),
        )
        val movedUp = PlaylistController.moveItem(items, 1, moveUp = true)
        assertEquals(listOf("b", "a", "c"), movedUp.map { it.id })

        val movedDown = PlaylistController.moveItem(items, 1, moveUp = false)
        assertEquals(listOf("a", "c", "b"), movedDown.map { it.id })

        // Out-of-bounds move is a no-op
        assertEquals(items, PlaylistController.moveItem(items, 0, moveUp = true))
        assertEquals(items, PlaylistController.moveItem(items, 2, moveUp = false))

        assertEquals(1, PlaylistController.nextIndex(0, 3, wrap = false))
        assertEquals(2, PlaylistController.nextIndex(2, 3, wrap = false))
        assertEquals(0, PlaylistController.nextIndex(2, 3, wrap = true))
        assertEquals(0, PlaylistController.previousIndex(0, 3))
        assertEquals(1, PlaylistController.previousIndex(2, 3))
    }

    @Test
    fun playlistItemDetectsPortraitAndLandscapeWithRotation() {
        val rawLandscapeRotated = PlaylistVideoItem(
            uriString = "content://phone_clip.mp4",
            title = "Vertical Phone Clip",
            durationMs = 95_000L,
            width = 1920,
            height = 1080,
            rotationDeg = 90,
        )
        assertTrue(rawLandscapeRotated.isPortrait)
        assertEquals(1080, rawLandscapeRotated.displayWidth)
        assertEquals(1920, rawLandscapeRotated.displayHeight)
        assertEquals("Portrait 1080×1920", rawLandscapeRotated.orientationLabel)

        val landscape = PlaylistVideoItem(
            uriString = "content://desk.mp4",
            title = "Wide Clip",
            durationMs = 12_000L,
            width = 1280,
            height = 720,
            rotationDeg = 0,
        )
        assertFalse(landscape.isPortrait)
        assertEquals("Landscape 1280×720", landscape.orientationLabel)
    }

    @Test
    fun durationFormattingHandlesSecondsMinutesAndHours() {
        assertEquals("--:--", PlaylistController.formatDurationMs(0L))
        assertEquals("00:09", PlaylistController.formatDurationMs(9_000L))
        assertEquals("02:05", PlaylistController.formatDurationMs(125_000L))
        assertEquals("1:01:02", PlaylistController.formatDurationMs(3_662_000L))
    }

    @Test
    fun rtmpKeyframeIntervalIsClampedAndPresetsAreFacebookReady() {
        assertEquals(1, RtmpSettings(keyframeIntervalSec = 0).safeKeyframeIntervalSec())
        assertEquals(2, RtmpSettings(keyframeIntervalSec = 2).safeKeyframeIntervalSec())
        assertEquals(4, RtmpSettings(keyframeIntervalSec = 10).safeKeyframeIntervalSec())

        val vertical = StreamPreset.FB_VERTICAL_30
        assertEquals(OutputFormat.PORTRAIT_9_16, vertical.format)
        assertEquals(2, vertical.keyframeIntervalSec)
        assertEquals(30, vertical.fps)

        assertTrue(StreamPreset.entries.all { it.keyframeIntervalSec in 1..4 })
        assertTrue(StreamPreset.entries.all { it.videoBitrateKbps in 600..25_000 })
    }

    @Test
    fun diagnoseNoVideoReasonExplainsExactBottleneck() {
        val noScreenFrames = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            activeSourceMode = "screen",
            screenFramesCaptured = 0L,
        )
        assertTrue(noScreenFrames.diagnoseNoVideoReason().contains("MediaProjection"))

        val decoderErr = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            activeSourceMode = "hls",
            decoderFrames = 0L,
            decoderErrors = 1L,
            lastDecoderError = "IO_BAD_HTTP_STATUS",
        )
        assertTrue(decoderErr.diagnoseNoVideoReason().contains("IO_BAD_HTTP_STATUS"))

        val noAvcHeader = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            activeSourceMode = "local_video",
            decoderFrames = 15L,
            encodedFrames = 10L,
            avcSeqHeaderSent = false,
        )
        assertTrue(noAvcHeader.diagnoseNoVideoReason().contains("SPS/PPS"))

        val healthy = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            mediaStage = MediaStage.TRANSMITTING,
            activeSourceMode = "local_video",
            decoderFrames = 120L,
            encodedFrames = 120L,
            avcSeqHeaderSent = true,
            keyframesSent = 2L,
            videoPacketsSent = 120L,
            audioPacketsSent = 200L,
        )
        assertTrue(healthy.diagnoseNoVideoReason().contains("healthy", ignoreCase = true))
    }
}
