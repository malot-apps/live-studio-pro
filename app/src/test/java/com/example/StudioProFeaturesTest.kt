package com.example

import com.example.model.AudioMixSettings
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.NetworkHealth
import com.example.model.PipLayout
import com.example.model.ScheduleAction
import com.example.model.StudioLayer
import com.example.model.StudioScene
import com.example.model.StudioTab
import com.example.util.StudioGraphicsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StudioProFeaturesTest {

    @Test
    fun animationState_none_isIdentity() {
        val state = StudioGraphicsMath.computeAnimationState(LayerAnimation.NONE, 1.5f, 1234L, 720f)
        assertEquals(1f, state.scaleMultiplier, 0.0001f)
        assertEquals(1f, state.alphaMultiplier, 0.0001f)
        assertEquals(0f, state.offsetYDeltaPx, 0.0001f)
        assertEquals(0f, state.scrollProgress, 0.0001f)
    }

    @Test
    fun animationState_pulse_staysWithinBounds() {
        for (t in 0L..5000L step 125L) {
            val state = StudioGraphicsMath.computeAnimationState(LayerAnimation.PULSE, 1.0f, t, 720f)
            assertTrue("scaleMultiplier out of range: ${state.scaleMultiplier}", state.scaleMultiplier in 0.93f..1.07f)
        }
    }

    @Test
    fun animationState_slideIn_oscillatesProportionallyToStageHeight() {
        val state = StudioGraphicsMath.computeAnimationState(LayerAnimation.SLIDE_IN, 1.0f, 455L, 1000f)
        assertTrue(kotlin.math.abs(state.offsetYDeltaPx) <= 18.5f)
        assertTrue(kotlin.math.abs(state.offsetYDeltaPx) > 10f)
    }

    @Test
    fun animationState_fadeCycle_staysVisible() {
        for (t in 0L..4000L step 100L) {
            val state = StudioGraphicsMath.computeAnimationState(LayerAnimation.FADE_CYCLE, 2.0f, t, 720f)
            assertTrue(state.alphaMultiplier in 0.54f..1.01f)
        }
    }

    @Test
    fun animationState_scroll_wrapsBetweenZeroAndOne() {
        val state = StudioGraphicsMath.computeAnimationState(LayerAnimation.SCROLL, 1.5f, 15_000L, 720f)
        assertTrue(state.scrollProgress >= 0f && state.scrollProgress < 1f)
    }

    @Test
    fun pipRect_noneReturnsNull_sideBySideUsesRightHalf() {
        assertNull(StudioGraphicsMath.computePipRect(PipLayout.NONE, 0.28f))
        val split = StudioGraphicsMath.computePipRect(PipLayout.SIDE_BY_SIDE, 0.28f)
        assertNotNull(split)
        assertEquals(0.5f, split!!.left, 0.0001f)
        assertEquals(1f, split.right, 0.0001f)
        assertEquals(0f, split.top, 0.0001f)
        assertEquals(1f, split.bottom, 0.0001f)
    }

    @Test
    fun pipRect_cornersStayInsideViewport() {
        val corners = listOf(
            PipLayout.CAM_BOTTOM_RIGHT,
            PipLayout.CAM_BOTTOM_LEFT,
            PipLayout.CAM_TOP_RIGHT,
            PipLayout.CAM_TOP_LEFT,
        )
        for (layout in corners) {
            val rect = StudioGraphicsMath.computePipRect(layout, 0.99f) // should clamp to 0.45f
            assertNotNull(rect)
            assertTrue(rect!!.left >= 0f && rect.top >= 0f)
            assertTrue(rect.right <= 1f && rect.bottom <= 1f)
            assertTrue(rect.right - rect.left <= 0.46f)
        }
    }

    @Test
    fun mixPcm16_addsWithGainAndClampsOverflow() {
        val pBytes = ByteArray(8)
        val sBytes = ByteArray(8)
        val out = ByteArray(8)
        ByteBuffer.wrap(pBytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 10000)
            putShort(2, 30000)
            putShort(4, -30000)
            putShort(6, 500)
        }
        ByteBuffer.wrap(sBytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 8000)
            putShort(2, 20000)
            putShort(4, -20000)
            putShort(6, -1000)
        }
        StudioGraphicsMath.mixPcm16(
            primary = pBytes,
            primaryLength = 8,
            primaryGain = 1.0f,
            secondary = sBytes,
            secondaryGain = 0.5f,
            masterMuted = false,
            outBuffer = out,
        )
        val oBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(14000, oBuf.getShort(0).toInt())
        assertEquals(Short.MAX_VALUE.toInt(), oBuf.getShort(2).toInt())
        assertEquals(Short.MIN_VALUE.toInt(), oBuf.getShort(4).toInt())
        assertEquals(0, oBuf.getShort(6).toInt())
    }

    @Test
    fun mixPcm16_masterMuteZeroesOutput() {
        val pBytes = ByteArray(8) { 0x42 }
        val out = ByteArray(8) { 0x7F }
        StudioGraphicsMath.mixPcm16(pBytes, 8, 1f, pBytes, 1f, masterMuted = true, outBuffer = out)
        assertTrue(out.all { it == 0.toByte() })
    }

    @Test
    fun networkHealth_qualityLabelsMatchThresholds() {
        assertEquals("OFFLINE", NetworkHealth(isConnected = false).qualityLabel)
        assertEquals("STRONG", NetworkHealth(isConnected = true, upstreamKbps = 8000).qualityLabel)
        assertEquals("GOOD", NetworkHealth(isConnected = true, upstreamKbps = 3000).qualityLabel)
        assertEquals("LOW", NetworkHealth(isConnected = true, upstreamKbps = 500).qualityLabel)
        assertEquals("ONLINE", NetworkHealth(isConnected = true, upstreamKbps = 0).qualityLabel)
    }

    @Test
    fun studioModels_defaultsAndEnumLookups() {
        assertEquals(6, StudioTab.entries.size)
        assertEquals(LayerType.TICKER, LayerType.fromId("ticker"))
        assertEquals(LayerAnimation.SCROLL, LayerAnimation.fromId("scroll"))
        assertEquals(PipLayout.SIDE_BY_SIDE, PipLayout.fromId("split"))
        assertEquals(ScheduleAction.START_RECORD, ScheduleAction.fromId("record"))

        val scene = StudioScene(
            name = "Test Scene",
            pipLayout = PipLayout.CAM_BOTTOM_RIGHT,
            layers = listOf(StudioLayer(name = "News", type = LayerType.TICKER, animation = LayerAnimation.SCROLL)),
        )
        assertTrue(scene.pipLayout.isEnabled)
        assertFalse(AudioMixSettings().masterMuted)
    }
}
