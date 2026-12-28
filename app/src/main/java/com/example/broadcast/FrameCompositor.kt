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
import com.example.model.LayerType
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import kotlin.math.max
import kotlin.math.min

/**
 * Offscreen Canvas compositor that blends the active video source (with crop, zoom, pan, rotate, flip)
 * and every visible overlay layer into an output Bitmap, then converts it to YUV420 for MediaCodec.
 */
class FrameCompositor(private val context: Context) {

    private var outBitmap: Bitmap? = null
    private var outCanvas: Canvas? = null
    private var pixelBuffer: IntArray = IntArray(0)
    private var yuvBuffer: ByteArray = ByteArray(0)
    private val imageCache = mutableMapOf<String, Bitmap>()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun composite(
        width: Int,
        height: Int,
        sourceBitmap: Bitmap?,
        sourceTransform: SourceTransform,
        layers: List<StudioLayer>,
    ): Bitmap {
        val target = outBitmap?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                outBitmap?.recycle()
                outBitmap = it
                outCanvas = Canvas(it)
            }
        val canvas = outCanvas ?: Canvas(target).also { outCanvas = it }
        canvas.drawColor(Color.rgb(10, 13, 18)) // Obsidian stage matte

        // 1. Base video source with crop, zoom, pan, rotation & flip
        if (sourceBitmap != null && !sourceBitmap.isRecycled) {
            drawSource(canvas, width, height, sourceBitmap, sourceTransform)
        } else {
            drawStandbyPattern(canvas, width, height)
        }

        // 2. Visible overlay layers in Z-order
        for (layer in layers) {
            if (!layer.visible) continue
            drawLayer(canvas, width, height, layer)
        }

        return target
    }

    private fun drawStandbyPattern(canvas: Canvas, width: Int, height: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 212, 255)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.28f
        canvas.drawCircle(cx, cy, r, paint)
        canvas.drawCircle(cx, cy, r * 0.65f, paint)
        canvas.drawLine(cx - r * 1.2f, cy, cx + r * 1.2f, cy, paint)
        canvas.drawLine(cx, cy - r * 1.2f, cx, cy + r * 1.2f, paint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 154, 168, 188)
            textSize = height * 0.032f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("LIVE STUDIO PRO  •  NO ACTIVE VIDEO SOURCE", cx, cy + r * 1.45f, labelPaint)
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

    private fun drawLayer(canvas: Canvas, outW: Int, outH: Int, layer: StudioLayer) {
        val cx = outW * (0.5f + layer.offsetX)
        val cy = outH * (0.5f + layer.offsetY)
        val alphaInt = (layer.opacity.coerceIn(0f, 1f) * 255).toInt()
        val scaleFactor = layer.scale.coerceIn(0.2f, 3.5f)
        val densityScale = outH / 400f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        canvas.scale(scaleFactor, scaleFactor)

        when (layer.type) {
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
                val padX = 16f * densityScale * 0.6f
                val padY = 8f * densityScale * 0.6f
                val boxRect = RectF(
                    -textW / 2f - padX,
                    fm.ascent - padY,
                    textW / 2f + padX,
                    fm.descent + padY,
                )
                if (layer.showBackground) {
                    bgPaint.color = applyAlpha(layer.bgColorArgb.toInt(), alphaInt)
                    val radius = 8f * densityScale * 0.6f
                    canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
                }
                canvas.drawText(text, 0f, 0f, textPaint)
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
                val rect = RectF(-boxW / 2f, -boxH / 2f, boxW / 2f, boxH / 2f)

                bgPaint.color = applyAlpha(layer.bgColorArgb.toInt(), alphaInt)
                canvas.drawRoundRect(rect, 6f * densityScale, 6f * densityScale, bgPaint)

                bgPaint.color = applyAlpha(layer.accentColorArgb.toInt(), alphaInt)
                canvas.drawRect(rect.left, rect.top, rect.left + barW, rect.bottom, bgPaint)

                val tx = rect.left + barW + padX
                textPaint.color = applyAlpha(layer.textColorArgb.toInt(), alphaInt)
                textPaint.textSize = titleSize
                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                canvas.drawText(title, tx, rect.top + titleSize + 4f * densityScale, textPaint)

                if (sub.isNotBlank()) {
                    textPaint.color = applyAlpha(Color.rgb(180, 198, 218), alphaInt)
                    textPaint.textSize = subSize
                    textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    canvas.drawText(sub, tx, rect.bottom - 7f * densityScale, textPaint)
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

    fun loadCachedBitmap(uriString: String): Bitmap? {
        imageCache[uriString]?.let { if (!it.isRecycled) return it }
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                // Downscale huge photos to max 1280px for real-time compositing speed
                val maxDim = max(bmp.width, bmp.height)
                val scaled = if (maxDim > 1280) {
                    val ratio = 1280f / maxDim
                    val m = Matrix().apply { postScale(ratio, ratio) }
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
                        if (it != bmp) bmp.recycle()
                    }
                } else {
                    bmp
                }
                if (imageCache.size > 12) {
                    val firstKey = imageCache.keys.firstOrNull()
                    if (firstKey != null) imageCache.remove(firstKey)?.recycle()
                }
                imageCache[uriString] = scaled
                scaled
            }
        }.getOrNull()
    }

    /**
     * Converts an ARGB Bitmap to NV12 (semi-planar UV) or I420 (planar U then V) YUV420 bytes,
     * respecting hardware encoder stride and sliceHeight alignment.
     */
    fun bitmapToYuv420(
        bitmap: Bitmap,
        semiPlanar: Boolean,
        stride: Int = bitmap.width,
        sliceHeight: Int = bitmap.height,
    ): ByteArray {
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
        if (yuvBuffer.size != requiredYuv) yuvBuffer = ByteArray(requiredYuv)

        bitmap.getPixels(pixelBuffer, 0, width, 0, 0, width, height)

        val uBase = yPlaneSize
        val vBase = yPlaneSize + uvStride * uvHeight

        var p = 0
        for (j in 0 until height) {
            val yRowOffset = j * actualStride
            val uvRow = j shr 1
            for (i in 0 until width) {
                val c = pixelBuffer[p++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuvBuffer[yRowOffset + i] = y.coerceIn(0, 255).toByte()

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (semiPlanar) {
                        val uvIdx = uBase + uvRow * actualStride + i
                        if (uvIdx + 1 < yuvBuffer.size) {
                            yuvBuffer[uvIdx] = u.coerceIn(0, 255).toByte()
                            yuvBuffer[uvIdx + 1] = v.coerceIn(0, 255).toByte()
                        }
                    } else {
                        val uvCol = i shr 1
                        val uIdx = uBase + uvRow * uvStride + uvCol
                        val vIdx = vBase + uvRow * uvStride + uvCol
                        if (uIdx < yuvBuffer.size && vIdx < yuvBuffer.size) {
                            yuvBuffer[uIdx] = u.coerceIn(0, 255).toByte()
                            yuvBuffer[vIdx] = v.coerceIn(0, 255).toByte()
                        }
                    }
                }
            }
        }
        return yuvBuffer
    }

    /**
     * Writes an ARGB Bitmap directly into MediaCodec's native YUV_420_888 input Image planes
     * using each plane's exact rowStride and pixelStride. Returns total plane buffer span to queue.
     */
    fun fillYuv420ImagePlanes(
        bitmap: Bitmap,
        image: android.media.Image,
    ): Int {
        val width = min(bitmap.width, image.width)
        val height = min(bitmap.height, image.height)
        val totalPixels = bitmap.width * bitmap.height
        if (pixelBuffer.size != totalPixels) pixelBuffer = IntArray(totalPixels)
        bitmap.getPixels(pixelBuffer, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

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

        for (j in 0 until height) {
            var p = j * bitmap.width
            val yRowBase = j * yRowStride
            val uvRow = j shr 1
            val uRowBase = uvRow * uRowStride
            val vRowBase = uvRow * vRowStride
            for (i in 0 until width) {
                val c = pixelBuffer[p++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val yIdx = yRowBase + i * yPixStride
                if (yIdx < yLimit) yBuf.put(yIdx, y.coerceIn(0, 255).toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val uvCol = i shr 1
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val uIdx = uRowBase + uvCol * uPixStride
                    val vIdx = vRowBase + uvCol * vPixStride
                    if (uIdx < uLimit) uBuf.put(uIdx, u.coerceIn(0, 255).toByte())
                    if (vIdx < vLimit) vBuf.put(vIdx, v.coerceIn(0, 255).toByte())
                }
            }
        }
        return yLimit + uLimit + vLimit
    }

    fun release() {
        outBitmap?.recycle()
        outBitmap = null
        outCanvas = null
        imageCache.values.forEach { runCatching { it.recycle() } }
        imageCache.clear()
    }
}
