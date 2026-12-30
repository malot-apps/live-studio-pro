package com.example.broadcast

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.PipLayout
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import com.example.util.StudioGraphicsMath
import kotlin.math.max
import kotlin.math.min

/**
 * Offscreen Canvas compositor that blends the active video source (with crop, zoom, pan, rotate, flip)
 * and every visible overlay layer into an output Bitmap, then converts it to YUV420 for MediaCodec.
 */
class FrameCompositor(private val context: Context) {

    private val lock = Any()
    private var outBitmap: Bitmap? = null
    private var outCanvas: Canvas? = null
    private var pixelBuffer: IntArray = IntArray(0)
    private var yuvBuffer: ByteArray = ByteArray(0)
    private val imageCache: LinkedHashMap<String, Bitmap> = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            if (size > MAX_CACHED_IMAGES) {
                eldest?.value?.let { if (!it.isRecycled) runCatching { it.recycle() } }
                return true
            }
            return false
        }
    }
    private val failedImageUris = mutableSetOf<String>()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reusablePath = android.graphics.Path()
    private val reusableRectF = RectF()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.argb(230, 0, 212, 255)
    }
    private val standbyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(38, 0, 212, 255)
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val standbyLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 154, 168, 188)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun composite(
        width: Int,
        height: Int,
        sourceBitmap: Bitmap?,
        sourceTransform: SourceTransform,
        layers: List<StudioLayer>,
        secondaryBitmap: Bitmap? = null,
        pipLayout: PipLayout = PipLayout.NONE,
        pipScale: Float = 0.28f,
        frameTimeMs: Long = System.currentTimeMillis(),
    ): Bitmap = synchronized(lock) {
        val target = outBitmap?.takeIf { !it.isRecycled && it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                outBitmap?.let { old -> if (!old.isRecycled) runCatching { old.recycle() } }
                outBitmap = it
                outCanvas = Canvas(it)
            }
        val canvas = outCanvas ?: Canvas(target).also { outCanvas = it }
        canvas.drawColor(Color.rgb(10, 13, 18)) // Obsidian stage matte

        // 1. Base video source with crop, zoom, pan, rotation & flip
        if (pipLayout == PipLayout.SIDE_BY_SIDE && secondaryBitmap != null && !secondaryBitmap.isRecycled) {
            // Left half: primary source
            canvas.save()
            canvas.clipRect(0f, 0f, width / 2f, height.toFloat())
            if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                drawSource(canvas, width, height, sourceBitmap, sourceTransform)
            } else {
                drawStandbyPattern(canvas, width / 2, height)
            }
            canvas.restore()
            // Right half: secondary source (camera PiP)
            canvas.save()
            canvas.clipRect(width / 2f, 0f, width.toFloat(), height.toFloat())
            drawBitmapCoverInRect(canvas, secondaryBitmap, RectF(width / 2f, 0f, width.toFloat(), height.toFloat()))
            canvas.restore()
            canvas.drawLine(width / 2f, 0f, width / 2f, height.toFloat(), borderPaint)
        } else {
            if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                drawSource(canvas, width, height, sourceBitmap, sourceTransform)
            } else {
                drawStandbyPattern(canvas, width, height)
            }
            // Picture-in-Picture overlay window (e.g., Camera over Screen / MP4 / HLS)
            val pipNorm = StudioGraphicsMath.computePipRect(pipLayout, pipScale)
            if (pipNorm != null && secondaryBitmap != null && !secondaryBitmap.isRecycled) {
                val dst = reusableRectF.apply {
                    set(
                        pipNorm.left * width,
                        pipNorm.top * height,
                        pipNorm.right * width,
                        pipNorm.bottom * height,
                    )
                }
                val radius = height * 0.02f
                reusablePath.reset()
                reusablePath.addRoundRect(dst, radius, radius, android.graphics.Path.Direction.CW)
                canvas.save()
                canvas.clipPath(reusablePath)
                drawBitmapCoverInRect(canvas, secondaryBitmap, dst)
                canvas.restore()
                canvas.drawRoundRect(dst, radius, radius, borderPaint)
            }
        }

        // 2. Visible overlay layers in Z-order with deterministic animations
        for (layer in layers) {
            if (!layer.visible) continue
            drawLayer(canvas, width, height, layer, frameTimeMs)
        }

        return target
    }

    private fun drawBitmapCoverInRect(canvas: Canvas, src: Bitmap, dst: RectF) {
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        if (sw <= 0f || sh <= 0f) return
        val scale = max(dst.width() / sw, dst.height() / sh)
        val drawW = sw * scale
        val drawH = sh * scale
        val drawRect = RectF(
            dst.centerX() - drawW / 2f,
            dst.centerY() - drawH / 2f,
            dst.centerX() + drawW / 2f,
            dst.centerY() + drawH / 2f,
        )
        bitmapPaint.alpha = 255
        canvas.drawBitmap(src, null, drawRect, bitmapPaint)
    }

    private fun drawStandbyPattern(canvas: Canvas, width: Int, height: Int) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.28f
        canvas.drawCircle(cx, cy, r, standbyStrokePaint)
        canvas.drawCircle(cx, cy, r * 0.65f, standbyStrokePaint)
        canvas.drawLine(cx - r * 1.2f, cy, cx + r * 1.2f, cy, standbyStrokePaint)
        canvas.drawLine(cx, cy - r * 1.2f, cx, cy + r * 1.2f, standbyStrokePaint)

        standbyLabelPaint.textSize = height * 0.032f
        canvas.drawText("LIVE STUDIO PRO  •  NO ACTIVE VIDEO SOURCE", cx, cy + r * 1.45f, standbyLabelPaint)
    }

    private fun drawSource(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        src: Bitmap,
        t: SourceTransform,
    ) {
        val srcW = src.width.toFloat()
        val srcH = src.height.toFloat()
        if (srcW <= 0f || srcH <= 0f) return

        val cLeft = (t.cropLeft.coerceIn(0f, 0.42f) * srcW).toInt()
        val cTop = (t.cropTop.coerceIn(0f, 0.42f) * srcH).toInt()
        val cRight = ((1f - t.cropRight.coerceIn(0f, 0.42f)) * srcW).toInt()
        val cBottom = ((1f - t.cropBottom.coerceIn(0f, 0.42f)) * srcH).toInt()
        if (cRight <= cLeft || cBottom <= cTop) return

        val cropRect = Rect(cLeft, cTop, cRight, cBottom)
        val cropW = (cRight - cLeft).toFloat()
        val cropH = (cBottom - cTop).toFloat()

        // Fit-cover math centered in output frame
        val fitScale = max(outW / cropW, outH / cropH)
        val drawW = cropW * fitScale
        val drawH = cropH * fitScale

        val dstRect = RectF(
            (outW - drawW) / 2f,
            (outH - drawH) / 2f,
            (outW + drawW) / 2f,
            (outH + drawH) / 2f,
        )

        canvas.save()
        canvas.translate(outW / 2f + t.panX * outW, outH / 2f + t.panY * outH)
        canvas.rotate(t.rotationDeg)
        val sx = (if (t.flipHorizontal) -1f else 1f) * t.zoom.coerceIn(0.5f, 4f)
        val sy = t.zoom.coerceIn(0.5f, 4f)
        canvas.scale(sx, sy)
        canvas.translate(-outW / 2f, -outH / 2f)
        bitmapPaint.alpha = 255
        canvas.drawBitmap(src, cropRect, dstRect, bitmapPaint)
        canvas.restore()
    }

    private fun drawTextWithOptionalShadow(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        shadowAlpha: Int,
        drawShadow: Boolean,
    ) {
        if (drawShadow && shadowAlpha > 0) {
            val offset = (paint.textSize * 0.06f).coerceIn(1.5f, 4f)
            shadowPaint.set(paint)
            shadowPaint.color = applyAlpha(Color.argb(200, 0, 0, 0), shadowAlpha)
            canvas.drawText(text, x + offset, y + offset, shadowPaint)
        }
        canvas.drawText(text, x, y, paint)
    }

    private fun drawLayer(canvas: Canvas, outW: Int, outH: Int, layer: StudioLayer, frameTimeMs: Long) {
        val anim = StudioGraphicsMath.computeAnimationState(
            animation = layer.animation,
            speed = layer.animationSpeed,
            timeMs = frameTimeMs,
            stageHeightPx = outH.toFloat(),
        )
        val cx = outW * (0.5f + layer.offsetX)
        val cy = outH * (0.5f + layer.offsetY) + anim.offsetYDeltaPx
        val alphaInt = (layer.opacity.coerceIn(0f, 1f) * anim.alphaMultiplier * 255).toInt().coerceIn(0, 255)
        val scaleFactor = (layer.scale * anim.scaleMultiplier).coerceIn(0.2f, 3.8f)
        val densityScale = outH / 400f

        if (layer.type == LayerType.TICKER) {
            val barH = (layer.fontSizeSp * 1.9f * densityScale * scaleFactor.coerceIn(0.6f, 1.8f))
                .coerceIn(outH * 0.055f, outH * 0.16f)
            val top = (cy - barH / 2f).coerceIn(0f, outH - barH)
            val bot = top + barH

            if (layer.showBackground) {
                bgPaint.color = applyAlpha(layer.bgColorArgb.toInt(), alphaInt)
                canvas.drawRect(0f, top, outW.toFloat(), bot, bgPaint)
                // Crisp broadcast top hairline accent
                bgPaint.color = applyAlpha(layer.accentColorArgb.toInt(), (alphaInt * 0.85f).toInt())
                canvas.drawRect(0f, top, outW.toFloat(), top + (2f * densityScale).coerceAtLeast(2f), bgPaint)
            }

            val badgeText = layer.subtitle.ifBlank { "LIVE" }.uppercase()
            val badgeFontSize = barH * 0.42f
            textPaint.apply {
                textSize = badgeFontSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val badgeW = max(textPaint.measureText(badgeText) + barH * 0.72f, barH * 1.8f)
            val scrollText = layer.text.ifBlank { "LIVE STUDIO PRO  •  Welcome to our live broadcast" }
            val tickerSize = barH * 0.46f
            textPaint.apply {
                textSize = tickerSize
                color = applyAlpha(layer.textColorArgb.toInt(), alphaInt)
                textAlign = Paint.Align.LEFT
            }
            val measuredMsgW = textPaint.measureText(scrollText)
            val msgLoopStride = measuredMsgW + outW * 0.30f
            val scrollAreaW = (outW - badgeW).coerceAtLeast(100f)
            val xOffset = if (layer.animation == LayerAnimation.SCROLL) {
                badgeW + StudioGraphicsMath.computeTickerOffsetX(anim.scrollProgress, scrollAreaW, msgLoopStride)
            } else {
                badgeW + 14f * densityScale
            }
            canvas.save()
            canvas.clipRect(badgeW, top, outW.toFloat(), bot)
            val fm = textPaint.fontMetrics
            val baseline = top + (barH - (fm.ascent + fm.descent)) / 2f
            drawTextWithOptionalShadow(canvas, scrollText, xOffset, baseline, textPaint, alphaInt, !layer.showBackground)
            if (layer.animation == LayerAnimation.SCROLL) {
                drawTextWithOptionalShadow(canvas, scrollText, xOffset + msgLoopStride, baseline, textPaint, alphaInt, !layer.showBackground)
            }
            canvas.restore()

            val badgeColorInt = layer.accentColorArgb.toInt()
            bgPaint.color = applyAlpha(badgeColorInt, alphaInt)
            canvas.drawRect(0f, top, badgeW, bot, bgPaint)
            textPaint.apply {
                color = applyAlpha(StudioGraphicsMath.pickContrastForeground(badgeColorInt), alphaInt)
                textSize = badgeFontSize
                textAlign = Paint.Align.CENTER
            }
            val bfm = textPaint.fontMetrics
            canvas.drawText(badgeText, badgeW / 2f, top + (barH - (bfm.ascent + bfm.descent)) / 2f, textPaint)
            return
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        canvas.scale(scaleFactor, scaleFactor)

        when (layer.type) {
            LayerType.TICKER -> Unit
            LayerType.TEXT, LayerType.WATERMARK -> {
                val text = layer.text.ifBlank { if (layer.type == LayerType.WATERMARK) "LIVE STUDIO" else "Text" }
                textPaint.apply {
                    color = applyAlpha(layer.textColorArgb.toInt(), alphaInt)
                    textSize = layer.fontSizeSp * densityScale
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                val textW = textPaint.measureText(text)
                val padX = 16f * densityScale * 0.65f
                val padY = 8f * densityScale * 0.65f
                reusableRectF.set(
                    -textW / 2f - padX,
                    fm.ascent - padY,
                    textW / 2f + padX,
                    fm.descent + padY,
                )
                if (layer.showBackground) {
                    bgPaint.color = applyAlpha(layer.bgColorArgb.toInt(), alphaInt)
                    val radius = 8f * densityScale * 0.6f
                    canvas.drawRoundRect(reusableRectF, radius, radius, bgPaint)
                }
                drawTextWithOptionalShadow(canvas, text, 0f, 0f, textPaint, alphaInt, !layer.showBackground)
            }

            LayerType.LOWER_THIRD -> {
                val title = layer.text.ifBlank { "Live Broadcast" }
                val sub = layer.subtitle
                val titleSize = layer.fontSizeSp * densityScale
                val subSize = titleSize * 0.68f
                textPaint.apply {
                    textSize = titleSize
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.LEFT
                }
                val titleW = textPaint.measureText(title)
                textPaint.textSize = subSize
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                val subW = if (sub.isNotBlank()) textPaint.measureText(sub) else 0f

                val padX = 14f * densityScale
                val barW = 5f * densityScale
                val boxW = max(titleW, subW) + padX * 2f + barW
                val boxH = if (sub.isNotBlank()) titleSize + subSize + 18f * densityScale else titleSize + 16f * densityScale
                val rect = reusableRectF.apply { set(-boxW / 2f, -boxH / 2f, boxW / 2f, boxH / 2f) }

                if (layer.showBackground) {
                    bgPaint.color = applyAlpha(layer.bgColorArgb.toInt(), alphaInt)
                    canvas.drawRoundRect(rect, 6f * densityScale, 6f * densityScale, bgPaint)
                }

                bgPaint.color = applyAlpha(layer.accentColorArgb.toInt(), alphaInt)
                canvas.drawRect(rect.left, rect.top, rect.left + barW, rect.bottom, bgPaint)

                val tx = rect.left + barW + padX
                textPaint.color = applyAlpha(layer.textColorArgb.toInt(), alphaInt)
                textPaint.textSize = titleSize
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                drawTextWithOptionalShadow(canvas, title, tx, rect.top + titleSize + 4f * densityScale, textPaint, alphaInt, !layer.showBackground)

                if (sub.isNotBlank()) {
                    textPaint.color = applyAlpha(Color.rgb(180, 198, 218), alphaInt)
                    textPaint.textSize = subSize
                    textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    drawTextWithOptionalShadow(canvas, sub, tx, rect.bottom - 7f * densityScale, textPaint, alphaInt, !layer.showBackground)
                }
            }

            LayerType.LOGO, LayerType.IMAGE -> {
                val bmp = layer.imageUriString?.let { loadCachedBitmap(it) }
                if (bmp != null && !bmp.isRecycled) {
                    val cLeft = (layer.cropLeft.coerceIn(0f, 0.42f) * bmp.width).toInt()
                    val cTop = (layer.cropTop.coerceIn(0f, 0.42f) * bmp.height).toInt()
                    val cRight = ((1f - layer.cropRight.coerceIn(0f, 0.42f)) * bmp.width).toInt()
                    val cBottom = ((1f - layer.cropBottom.coerceIn(0f, 0.42f)) * bmp.height).toInt()
                    if (cRight > cLeft && cBottom > cTop) {
                        val srcRect = Rect(cLeft, cTop, cRight, cBottom)
                        val cropW = (cRight - cLeft).toFloat()
                        val cropH = (cBottom - cTop).toFloat()
                        val maxSide = if (layer.type == LayerType.LOGO) outH * 0.22f else outH * 0.36f
                        val aspect = cropW / cropH
                        val drawW = if (aspect >= 1f) maxSide else maxSide * aspect
                        val drawH = if (aspect >= 1f) maxSide / aspect else maxSide
                        bitmapPaint.alpha = alphaInt
                        canvas.drawBitmap(
                            bmp,
                            srcRect,
                            RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f),
                            bitmapPaint,
                        )
                    }
                } else {
                    // Clean badge placeholder when no image URI is attached yet
                    val side = outH * 0.14f
                    bgPaint.color = applyAlpha(layer.accentColorArgb.toInt(), (alphaInt * 0.85f).toInt())
                    canvas.drawRoundRect(
                        RectF(-side / 2f, -side / 2f, side / 2f, side / 2f),
                        10f,
                        10f,
                        bgPaint,
                    )
                    textPaint.apply {
                        color = applyAlpha(Color.WHITE, alphaInt)
                        textSize = side * 0.26f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                    canvas.drawText(if (layer.type == LayerType.LOGO) "LOGO" else "IMG", 0f, side * 0.09f, textPaint)
                }
            }
        }

        canvas.restore()
    }

    private fun applyAlpha(argb: Int, layerAlpha: Int): Int {
        val baseAlpha = (argb ushr 24) and 0xFF
        val combined = ((baseAlpha * layerAlpha) / 255).coerceIn(0, 255)
        return (argb and 0x00FFFFFF) or (combined shl 24)
    }

    fun putOverlayBitmapForTesting(key: String, bitmap: Bitmap) {
        failedImageUris.remove(key)
        imageCache[key] = bitmap
    }

    fun loadCachedBitmap(uriString: String): Bitmap? {
        imageCache[uriString]?.let { if (!it.isRecycled) return it }
        if (uriString in failedImageUris) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            // Pass 1: read dimensions only to avoid huge RAM allocations on 12MP+ logos/photos
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = StudioGraphicsMath.computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_OVERLAY_DIM_PX)
            // Pass 2: decode downsampled ARGB bitmap
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = sampleSize
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                val maxDim = max(bmp.width, bmp.height)
                val scaled = if (maxDim > MAX_OVERLAY_DIM_PX) {
                    val ratio = MAX_OVERLAY_DIM_PX.toFloat() / maxDim
                    val m = Matrix().apply { postScale(ratio, ratio) }
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
                        if (it != bmp) bmp.recycle()
                    }
                } else {
                    bmp
                }
                imageCache[uriString] = scaled
                scaled
            }
        }.onFailure {
            failedImageUris.add(uriString)
        }.getOrNull()
    }

    private fun clampByte(v: Int): Byte = when {
        v <= 0 -> 0.toByte()
        v >= 255 -> 255.toByte()
        else -> v.toByte()
    }

    /**
     * Converts an ARGB Bitmap to NV12 (semi-planar UV) or I420 (planar U then V) YUV420 bytes,
     * respecting hardware encoder stride and sliceHeight alignment.
     * Optimized for 720p/1080p/4K by hoisting chroma subsampling out of the per-pixel branch.
     */
    fun bitmapToYuv420(
        bitmap: Bitmap,
        semiPlanar: Boolean,
        stride: Int = bitmap.width,
        sliceHeight: Int = bitmap.height,
    ): ByteArray = synchronized(lock) {
        val width = bitmap.width
        val height = bitmap.height
        val actualStride = max(stride, width)
        val actualSlice = max(sliceHeight, height)
        val totalPixels = width * height
        if (pixelBuffer.size != totalPixels) pixelBuffer = IntArray(totalPixels)

        val uvStride = (actualStride + 1) / 2
        val uvHeight = (actualSlice + 1) / 2
        val yPlaneSize = actualStride * actualSlice
        val uvTotalSize = if (semiPlanar) actualStride * uvHeight else 2 * uvStride * uvHeight
        val requiredYuv = yPlaneSize + uvTotalSize
        if (yuvBuffer.size != requiredYuv) {
            yuvBuffer = ByteArray(requiredYuv)
            // Neutral chroma fill (128) ensures hardware stride/sliceHeight padding never turns green.
            java.util.Arrays.fill(yuvBuffer, yPlaneSize, requiredYuv, 128.toByte())
        }

        val pixels = pixelBuffer
        val yuv = yuvBuffer
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val uBase = yPlaneSize
        val vBase = yPlaneSize + uvStride * uvHeight
        val evenHeight = height and 1.inv()
        val evenWidth = width and 1.inv()

        // Fast row-major Y pass + hoisted UV pass on even rows only (eliminates 75% of branches at 4K).
        var j = 0
        while (j < height) {
            val pxRow = j * width
            val yRowOffset = j * actualStride
            var i = 0
            while (i < width) {
                val c = pixels[pxRow + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                yuv[yRowOffset + i] = clampByte(((66 * r + 129 * g + 25 * b + 128) shr 8) + 16)
                i++
            }
            if ((j and 1) == 0 && j < evenHeight) {
                val uvRow = j shr 1
                if (semiPlanar) {
                    val uvRowBase = uBase + uvRow * actualStride
                    var uCol = 0
                    while (uCol < evenWidth) {
                        val c = pixels[pxRow + uCol]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        val idx = uvRowBase + uCol
                        if (idx + 1 < yuv.size) {
                            yuv[idx] = clampByte(((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128)
                            yuv[idx + 1] = clampByte(((112 * r - 94 * g - 18 * b + 128) shr 8) + 128)
                        }
                        uCol += 2
                    }
                } else {
                    val uRowBase = uBase + uvRow * uvStride
                    val vRowBase = vBase + uvRow * uvStride
                    var uCol = 0
                    while (uCol < evenWidth) {
                        val c = pixels[pxRow + uCol]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        val uvCol = uCol shr 1
                        val uIdx = uRowBase + uvCol
                        val vIdx = vRowBase + uvCol
                        if (uIdx < yuv.size && vIdx < yuv.size) {
                            yuv[uIdx] = clampByte(((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128)
                            yuv[vIdx] = clampByte(((112 * r - 94 * g - 18 * b + 128) shr 8) + 128)
                        }
                        uCol += 2
                    }
                }
            }
            j++
        }
        yuv
    }

    /**
     * Writes an ARGB Bitmap directly into MediaCodec's native YUV_420_888 input Image planes
     * using each plane's exact rowStride and pixelStride. Guards against aliased backing buffers
     * and returns the safe byte span to pass to MediaCodec.queueInputBuffer().
     */
    fun fillYuv420ImagePlanes(
        bitmap: Bitmap,
        image: android.media.Image,
    ): Int = synchronized(lock) {
        val width = min(bitmap.width, image.width)
        val height = min(bitmap.height, image.height)
        val totalPixels = bitmap.width * bitmap.height
        if (pixelBuffer.size != totalPixels) pixelBuffer = IntArray(totalPixels)
        val pixels = pixelBuffer
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixStride = vPlane.pixelStride

        val yLimit = yBuf.capacity()
        val uLimit = uBuf.capacity()
        val vLimit = vBuf.capacity()

        val evenWidth = width and 1.inv()
        val evenHeight = height and 1.inv()
        val bmpW = bitmap.width

        for (j in 0 until height) {
            val pxRow = j * bmpW
            val yRowBase = j * yRowStride
            if (yPixStride == 1 && yRowBase + width <= yLimit) {
                for (i in 0 until width) {
                    val c = pixels[pxRow + i]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    yBuf.put(yRowBase + i, clampByte(((66 * r + 129 * g + 25 * b + 128) shr 8) + 16))
                }
            } else {
                for (i in 0 until width) {
                    val c = pixels[pxRow + i]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val yIdx = yRowBase + i * yPixStride
                    if (yIdx < yLimit) yBuf.put(yIdx, clampByte(((66 * r + 129 * g + 25 * b + 128) shr 8) + 16))
                }
            }

            if ((j and 1) == 0 && j < evenHeight) {
                val uvRow = j shr 1
                val uRowBase = uvRow * uRowStride
                val vRowBase = uvRow * vRowStride
                var uCol = 0
                while (uCol < evenWidth) {
                    val c = pixels[pxRow + uCol]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val uvCol = uCol shr 1
                    val uIdx = uRowBase + uvCol * uPixStride
                    val vIdx = vRowBase + uvCol * vPixStride
                    if (uIdx < uLimit) uBuf.put(uIdx, clampByte(((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128))
                    if (vIdx < vLimit) vBuf.put(vIdx, clampByte(((112 * r - 94 * g - 18 * b + 128) shr 8) + 128))
                    uCol += 2
                }
            }
        }
        // On many hardware codecs Y/U/V share one backing ByteBuffer; avoid over-reporting capacity.
        val ySpan = min(yRowStride * height, yLimit)
        val uSpan = min(uRowStride * ((height + 1) / 2), uLimit)
        val vSpan = min(vRowStride * ((height + 1) / 2), vLimit)
        if (uBuf === yBuf || vBuf === yBuf) yLimit else ySpan + uSpan + vSpan
    }

    fun release() = synchronized(lock) {
        outBitmap?.let { if (!it.isRecycled) runCatching { it.recycle() } }
        outBitmap = null
        outCanvas = null
        imageCache.values.forEach { if (!it.isRecycled) runCatching { it.recycle() } }
        imageCache.clear()
        failedImageUris.clear()
    }

    companion object {
        private const val MAX_CACHED_IMAGES = 12
        private const val MAX_OVERLAY_DIM_PX = 1280
    }
}
