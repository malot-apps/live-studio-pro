package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.broadcast.FrameCompositor
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import com.example.util.StudioGraphicsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Verifies v2.2 Broadcast Graphics math, pixel-level FrameCompositor parity (the exact bitmap
 * sent into H.264 MediaCodec / RTMP & MP4), animation respect, edge crop, and scene isolation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BroadcastGraphicsTest {

    private fun solidSource(w: Int = 320, h: Int = 180, color: Int = Color.rgb(20, 32, 48)): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }

    private fun snapshotPixels(bmp: Bitmap): IntArray {
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return pixels
    }

    private fun countDifferentPixels(a: IntArray, b: IntArray): Int {
        var diff = 0
        for (i in a.indices) {
            if (a[i] != b[i]) diff++
        }
        return diff
    }

    @Test
    fun tickerOffsetScrollsMonotonicallyRightToLeft() {
        val xStart = StudioGraphicsMath.computeTickerOffsetX(0f, areaWidthPx = 400f, messageWidthPx = 200f)
        val xMid = StudioGraphicsMath.computeTickerOffsetX(0.5f, areaWidthPx = 400f, messageWidthPx = 200f)
        val xEnd = StudioGraphicsMath.computeTickerOffsetX(1f, areaWidthPx = 400f, messageWidthPx = 200f)

        assertEquals(400f, xStart, 0.01f)
        assertEquals(100f, xMid, 0.01f)
        assertEquals(-200f, xEnd, 0.01f)
        assertTrue(xStart > xMid && xMid > xEnd)
    }

    @Test
    fun pickContrastForegroundSelectsReadableInk() {
        val brightCyan = 0xFF00D4FF.toInt()
        val pureWhite = 0xFFFFFFFF.toInt()
        val amber = 0xFFFFB020.toInt()
        val darkObsidian = 0xFF0A0D12.toInt()
        val crimson = 0xFFFF3B4E.toInt()

        assertEquals(0xFF0A0D12.toInt(), StudioGraphicsMath.pickContrastForeground(brightCyan))
        assertEquals(0xFF0A0D12.toInt(), StudioGraphicsMath.pickContrastForeground(pureWhite))
        assertEquals(0xFF0A0D12.toInt(), StudioGraphicsMath.pickContrastForeground(amber))
        assertEquals(0xFFFFFFFF.toInt(), StudioGraphicsMath.pickContrastForeground(darkObsidian))
        assertEquals(0xFFFFFFFF.toInt(), StudioGraphicsMath.pickContrastForeground(crimson))
    }

    @Test
    fun computeInSampleSizeDownsamplesLargeImages() {
        assertEquals(1, StudioGraphicsMath.computeInSampleSize(640, 480, maxDim = 1280))
        assertEquals(1, StudioGraphicsMath.computeInSampleSize(1280, 720, maxDim = 1280))
        assertEquals(2, StudioGraphicsMath.computeInSampleSize(4000, 3000, maxDim = 1280))
        assertEquals(4, StudioGraphicsMath.computeInSampleSize(8000, 6000, maxDim = 1280))
    }

    @Test
    fun allLayerAlignPresetsStayWithinSafeStageBounds() {
        StudioGraphicsMath.LayerAlignPreset.entries.forEach { preset ->
            assertTrue("${preset.id} offsetX out of bounds", preset.offsetX in -0.45f..0.45f)
            assertTrue("${preset.id} offsetY out of bounds", preset.offsetY in -0.45f..0.45f)
        }
    }

    @Test
    fun compositorRendersLowerThirdWithAccentIntoOutputPixels() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(ctx)
        val src = solidSource()
        val basePixels = snapshotPixels(
            compositor.composite(320, 180, src, SourceTransform(), emptyList(), frameTimeMs = 0L),
        )

        val lowerThird = StudioLayer(
            id = "lt-1",
            name = "Host Lower Third",
            type = LayerType.LOWER_THIRD,
            text = "Anchor Name",
            subtitle = "Live Studio Pro",
            fontSizeSp = 16f,
            bgColorArgb = 0xE60D1520L,
            accentColorArgb = 0xFFFF3B4EL,
            textColorArgb = 0xFFFFFFFFL,
            offsetX = -0.14f,
            offsetY = 0.28f,
            showBackground = true,
            animation = LayerAnimation.NONE,
        )
        val rendered = compositor.composite(320, 180, src, SourceTransform(), listOf(lowerThird), frameTimeMs = 0L)
        val ltPixels = snapshotPixels(rendered)
        val diff = countDifferentPixels(basePixels, ltPixels)
        assertTrue("Expected lower third to modify encoded output pixels, got diff=$diff", diff > 200)

        // Verify red accent bar pixel actually appears in the lower half of output frame
        var foundRedAccent = false
        for (y in 90 until 180) {
            for (x in 0 until 240) {
                val p = ltPixels[y * 320 + x]
                if (Color.red(p) > 200 && Color.green(p) < 100 && Color.blue(p) < 120) {
                    foundRedAccent = true
                    break
                }
            }
            if (foundRedAccent) break
        }
        assertTrue("Expected crimson accent bar from lower third in composited output", foundRedAccent)
        compositor.release()
        src.recycle()
    }

    @Test
    fun compositorRendersTextWithAndWithoutBackdrop() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(ctx)
        val src = solidSource()

        val withBg = StudioLayer(
            id = "txt-bg",
            name = "Text BG",
            type = LayerType.TEXT,
            text = "LIVE",
            bgColorArgb = 0xE60A0D12L,
            textColorArgb = 0xFFFFFFFFL,
            showBackground = true,
        )
        val withoutBg = withBg.copy(id = "txt-nobg", showBackground = false)

        val bgPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(withBg), frameTimeMs = 0L))
        val noBgPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(withoutBg), frameTimeMs = 0L))
        val diff = countDifferentPixels(bgPixels, noBgPixels)
        assertTrue("Backdrop toggle must visibly alter composited output pixels, got diff=$diff", diff > 100)
        compositor.release()
        src.recycle()
    }

    @Test
    fun compositorRespectsTickerScrollVsStaticAnimation() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(ctx)
        val src = solidSource()

        val staticTicker = StudioLayer(
            id = "tk-static",
            name = "Static Ticker",
            type = LayerType.TICKER,
            text = "Breaking News Banner Text",
            subtitle = "LIVE",
            offsetY = 0.40f,
            animation = LayerAnimation.NONE,
            animationSpeed = 1f,
        )
        val staticT0 = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(staticTicker), frameTimeMs = 0L))
        val staticT1 = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(staticTicker), frameTimeMs = 2500L))
        assertEquals("Static ticker (NONE) must produce identical pixels across time", 0, countDifferentPixels(staticT0, staticT1))

        val scrollingTicker = staticTicker.copy(id = "tk-scroll", animation = LayerAnimation.SCROLL)
        val scrollT0 = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(scrollingTicker), frameTimeMs = 0L))
        val scrollT1 = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(scrollingTicker), frameTimeMs = 2500L))
        assertTrue(
            "Scrolling ticker (SCROLL) must advance message across frames",
            countDifferentPixels(scrollT0, scrollT1) > 40,
        )
        compositor.release()
        src.recycle()
    }

    @Test
    fun compositorRendersCachedLogoAndRespectsEdgeCrop() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(ctx)
        val src = solidSource()
        val basePixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), emptyList(), frameTimeMs = 0L))

        // Half green (left), half magenta (right) test logo
        val logoBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            eraseColor(Color.GREEN)
            c.drawRect(32f, 0f, 64f, 64f, android.graphics.Paint().apply { color = Color.MAGENTA })
        }
        val key = "test://brand-logo"
        compositor.putOverlayBitmapForTesting(key, logoBmp)

        val uncropped = StudioLayer(
            id = "logo-1",
            name = "Brand Logo",
            type = LayerType.LOGO,
            imageUriString = key,
            offsetX = 0f,
            offsetY = 0f,
            scale = 1.5f,
        )
        val cropped = uncropped.copy(cropRight = 0.42f)

        val uncroppedPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(uncropped), frameTimeMs = 0L))
        val croppedPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(cropped), frameTimeMs = 0L))

        assertTrue("Logo must render into encoded frame", countDifferentPixels(basePixels, uncroppedPixels) > 200)
        assertNotEquals("Cropping right half must alter composited logo pixels", 0, countDifferentPixels(uncroppedPixels, croppedPixels))
        compositor.release()
        src.recycle()
    }

    @Test
    fun sceneSpecificGraphicsSwitchOutputAndHiddenLayersSkipDrawing() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(ctx)
        val src = solidSource()
        val basePixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), emptyList(), frameTimeMs = 0L))

        val sceneALayer = StudioLayer(
            id = "sc-a",
            name = "Crimson Bug",
            type = LayerType.WATERMARK,
            text = "SCENE A",
            bgColorArgb = 0xFFFF3B4EL,
            offsetX = -0.25f,
            offsetY = -0.25f,
            showBackground = true,
        )
        val sceneBLayer = StudioLayer(
            id = "sc-b",
            name = "Emerald Lower",
            type = LayerType.LOWER_THIRD,
            text = "SCENE B",
            accentColorArgb = 0xFF16C784L,
            offsetX = 0.1f,
            offsetY = 0.25f,
            showBackground = true,
        )

        val sceneAPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(sceneALayer), frameTimeMs = 0L))
        val sceneBPixels = snapshotPixels(compositor.composite(320, 180, src, SourceTransform(), listOf(sceneBLayer), frameTimeMs = 0L))
        assertTrue("Switching scene graphics must change actual output pixels", countDifferentPixels(sceneAPixels, sceneBPixels) > 300)

        val hiddenPixels = snapshotPixels(
            compositor.composite(320, 180, src, SourceTransform(), listOf(sceneALayer.copy(visible = false)), frameTimeMs = 0L),
        )
        assertEquals("Hidden layers must draw zero pixels", 0, countDifferentPixels(basePixels, hiddenPixels))
        assertFalse(hiddenPixels.contentEquals(sceneAPixels))
        compositor.release()
        src.recycle()
    }
}
