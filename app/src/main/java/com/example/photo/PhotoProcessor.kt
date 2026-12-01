package com.example.photo

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.FaceDetector
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PhotoProcessor(private val context: Context) {

  suspend fun loadOrientedBitmap(uri: Uri, maxDim: Int = 1440): Bitmap? = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openUriStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
      sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = openUriStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
      ?: return@withContext null

    val exifOrientation = openUriStream(uri)?.use { stream ->
      runCatching {
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL

    val oriented = applyExifOrientation(decoded, exifOrientation)
    if (oriented != decoded) decoded.recycle()

    val w = oriented.width
    val h = oriented.height
    if (w > maxDim || h > maxDim) {
      val scale = maxDim.toFloat() / max(w, h).toFloat()
      val scaled = Bitmap.createScaledBitmap(
        oriented,
        max(1, (w * scale).toInt()),
        max(1, (h * scale).toInt()),
        true,
      )
      if (scaled != oriented) oriented.recycle()
      scaled
    } else {
      oriented
    }
  }

  /**
   * Computes a foreground alpha mask (0..255 per pixel, same dimensions as source).
   * Uses Android's built-in FaceDetector for portrait geometry priors combined with
   * border-palette background modeling and spatial feathering—fast, offline, and zero native bloat.
   */
  suspend fun extractForegroundMask(source: Bitmap): ByteArray = withContext(Dispatchers.Default) {
    val w = source.width
    val h = source.height
    val faceAnchor = detectPrimaryFace(source)

    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    // Sample top, left, and right border pixels to model background color
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var borderCount = 0L
    val margin = max(4, min(w, h) / 18)
    for (y in 0 until h) {
      val rowOffset = y * w
      for (x in 0 until w) {
        val isOuterBorder = x < margin || x >= w - margin || y < margin || (faceAnchor == null && y >= h - margin)
        if (isOuterBorder) {
          val c = pixels[rowOffset + x]
          sumR += Color.red(c)
          sumG += Color.green(c)
          sumB += Color.blue(c)
          borderCount++
        }
      }
    }
    val bgR = (sumR / borderCount.coerceAtLeast(1)).toFloat()
    val bgG = (sumG / borderCount.coerceAtLeast(1)).toFloat()
    val bgB = (sumB / borderCount.coerceAtLeast(1)).toFloat()

    val rawAlpha = FloatArray(w * h)
    val halfW = w / 2f
    val halfH = h / 2f

    for (y in 0 until h) {
      val rowOffset = y * w
      val normY = y.toFloat() / h.coerceAtLeast(1)
      val dy = (y - halfH) / halfH
      for (x in 0 until w) {
        val normX = x.toFloat() / w.coerceAtLeast(1)
        val c = pixels[rowOffset + x]
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)

        val dr = r - bgR
        val dg = g - bgG
        val db = b - bgB
        val colorDist = sqrt(dr * dr + dg * dg + db * db)

        val priorBoost = if (faceAnchor != null) {
          // Head ellipse around detected face + widening shoulders/torso down to bottom
          val fdx = (normX - faceAnchor.cx) / (faceAnchor.eyeDist * 1.45f).coerceAtLeast(0.14f)
          val fdy = (normY - faceAnchor.cy) / (faceAnchor.eyeDist * 1.85f).coerceAtLeast(0.16f)
          val headDist = sqrt(fdx * fdx + fdy * fdy)
          val headScore = if (headDist <= 1.25f) (1.25f - headDist) * 52f else 0f

          val torsoTop = faceAnchor.cy + faceAnchor.eyeDist * 0.8f
          val torsoScore = if (normY >= torsoTop) {
            val shoulderHalfW = (faceAnchor.eyeDist * (2.6f + (normY - torsoTop) * 1.6f)).coerceIn(0.20f, 0.48f)
            val tdx = abs(normX - faceAnchor.cx) / shoulderHalfW
            if (tdx <= 1.15f) (1.15f - tdx) * 44f else 0f
          } else 0f

          max(headScore, torsoScore)
        } else {
          val dx = (x - halfW) / halfW
          val distFromCenter = sqrt(dx * dx + dy * dy).coerceIn(0f, 1.4f)
          (1f - distFromCenter * 0.55f).coerceAtLeast(0f) * 34f
        }

        val score = colorDist + priorBoost
        rawAlpha[rowOffset + x] = ((score - 42f) / 38f).coerceIn(0f, 1f)
      }
    }

    // Fast separable 5-tap horizontal + vertical feathering for clean portrait edges
    val passH = FloatArray(w * h)
    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val x0 = (x - 2).coerceAtLeast(0)
        val x1 = (x - 1).coerceAtLeast(0)
        val x3 = (x + 1).coerceAtMost(w - 1)
        val x4 = (x + 2).coerceAtMost(w - 1)
        passH[row + x] = (rawAlpha[row + x0] + rawAlpha[row + x1] * 2f + rawAlpha[row + x] * 3f +
          rawAlpha[row + x3] * 2f + rawAlpha[row + x4]) / 9f
      }
    }

    val out = ByteArray(w * h)
    for (y in 0 until h) {
      val y0 = (y - 2).coerceAtLeast(0) * w
      val y1 = (y - 1).coerceAtLeast(0) * w
      val y2 = y * w
      val y3 = (y + 1).coerceAtMost(h - 1) * w
      val y4 = (y + 2).coerceAtMost(h - 1) * w
      for (x in 0 until w) {
        val smoothed = (passH[y0 + x] + passH[y1 + x] * 2f + passH[y2 + x] * 3f +
          passH[y3 + x] * 2f + passH[y4 + x]) / 9f
        out[y2 + x] = (smoothed.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
      }
    }
    out
  }

  private data class FaceAnchor(val cx: Float, val cy: Float, val eyeDist: Float)

  private fun detectPrimaryFace(source: Bitmap): FaceAnchor? {
    return runCatching {
      val maxDim = 280
      val scale = (maxDim.toFloat() / max(source.width, source.height)).coerceAtMost(1f)
      val scaledW = ((source.width * scale).toInt() / 2) * 2
      val scaledH = (source.height * scale).toInt().coerceAtLeast(2)
      if (scaledW < 8 || scaledH < 8) return null

      val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
      val rgb565 = scaled.copy(Bitmap.Config.RGB_565, false)
      if (scaled != source) scaled.recycle()
      if (rgb565 == null) return null

      val faces = arrayOfNulls<FaceDetector.Face>(2)
      val count = FaceDetector(scaledW, scaledH, 2).findFaces(rgb565, faces)
      rgb565.recycle()
      if (count <= 0) return null

      val best = faces.filterNotNull().maxByOrNull { it.confidence() } ?: return null
      if (best.confidence() < 0.35f) return null
      val mid = PointF()
      best.getMidPoint(mid)
      FaceAnchor(
        cx = (mid.x / scaledW).coerceIn(0.1f, 0.9f),
        cy = (mid.y / scaledH).coerceIn(0.1f, 0.85f),
        eyeDist = (best.eyesDistance() / min(scaledW, scaledH)).coerceIn(0.05f, 0.4f),
      )
    }.getOrNull()
  }

  suspend fun renderBitmap(
    source: Bitmap,
    foregroundMask: ByteArray?,
    state: PhotoEditState,
    includeOverlayText: Boolean = true,
  ): Bitmap = withContext(Dispatchers.Default) {
    val w = source.width
    val h = source.height
    val hasValidMask = foregroundMask != null && foregroundMask.size == w * h

    // 1. Prepare Foreground Copy (with optional Face Retouch)
    val foregroundBmp = if (state.faceRetouchEnabled && (state.skinSmooth > 0.02f || state.faceBrighten > 0.02f)) {
      applyEdgePreservingFaceRetouch(
        src = source,
        mask = if (hasValidMask) foregroundMask else null,
        smoothAmount = state.skinSmooth,
        brightenAmount = state.faceBrighten,
      )
    } else {
      source.copy(Bitmap.Config.ARGB_8888, true)
    }

    // 2. Apply Background Blur & Background Enhancer if segmented
    val bgCombined = if (hasValidMask && (state.bgBlurEnabled || state.bgEnhancerEnabled)) {
      composeBackgroundAndForeground(
        source = source,
        foreground = foregroundBmp,
        mask = foregroundMask!!,
        state = state,
      ).also { foregroundBmp.recycle() }
    } else {
      foregroundBmp
    }

    // 3. Apply Auto Enhance (Clarity + Sharpen + Vibrance/Contrast)
    val enhanced = if (state.enhanceEnabled && state.enhanceStrength > 0.02f) {
      applyAutoEnhance(bgCombined, state.enhanceStrength).also { bgCombined.recycle() }
    } else {
      bgCombined
    }

    // 4. Apply Global Colors / Filter Presets
    val colored = if (state.hasAnyColorAdjustments) {
      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(out)
      val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(buildColorMatrix(state))
      }
      canvas.drawBitmap(enhanced, 0f, 0f, paint)
      enhanced.recycle()
      if (state.vignette > 0.02f && !state.isTransparentCutout) {
        applyVignette(out, state.vignette)
      }
      out
    } else {
      enhanced
    }

    // 5. Rotation & Flip
    val transformed = if (state.rotationDegrees != 0f || state.flipHorizontal) {
      val m = Matrix().apply {
        if (state.flipHorizontal) postScale(-1f, 1f, colored.width / 2f, colored.height / 2f)
        if (state.rotationDegrees != 0f) postRotate(state.rotationDegrees)
      }
      Bitmap.createBitmap(colored, 0, 0, colored.width, colored.height, m, true).also {
        if (it != colored) colored.recycle()
      }
    } else {
      colored
    }

    // 6. Optional Text Overlay
    if (includeOverlayText && state.overlayText.isNotBlank()) {
      drawTextStamp(transformed, state)
    }

    transformed
  }

  private fun composeBackgroundAndForeground(
    source: Bitmap,
    foreground: Bitmap,
    mask: ByteArray,
    state: PhotoEditState,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)

    val replaceMode = if (state.bgEnhancerEnabled) state.bgMode else BgReplaceMode.KEEP_ORIGINAL

    when (replaceMode) {
      BgReplaceMode.TRANSPARENT -> Unit
      BgReplaceMode.SOLID_WHITE -> canvas.drawColor(Color.WHITE)
      BgReplaceMode.SOLID_DARK -> canvas.drawColor(Color.parseColor("#0B0D14"))
      BgReplaceMode.GRADIENT_SUNSET -> {
        val p = Paint().apply {
          shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            Color.parseColor("#FF2E63"),
            Color.parseColor("#7C3AED"),
            Shader.TileMode.CLAMP,
          )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
      }
      BgReplaceMode.GRADIENT_OCEAN -> {
        val p = Paint().apply {
          shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            Color.parseColor("#0EA5E9"),
            Color.parseColor("#14B8A6"),
            Shader.TileMode.CLAMP,
          )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
      }
      BgReplaceMode.KEEP_ORIGINAL -> {
        // Build background bitmap (enhanced and/or bokeh blurred)
        var bgWork = source.copy(Bitmap.Config.ARGB_8888, true)

        if (state.bgEnhancerEnabled && state.bgEnhanceBoost > 0.02f) {
          val boost = state.bgEnhanceBoost
          val enhancedBg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          val bgCanvas = Canvas(enhancedBg)
          val satMatrix = ColorMatrix().apply { setSaturation(1f + boost * 0.55f) }
          val c = 1f + boost * 0.22f
          val bright = boost * 14f
          val t = (-0.5f * c + 0.5f) * 255f + bright
          val toneMatrix = ColorMatrix(
            floatArrayOf(
              c, 0f, 0f, 0f, t,
              0f, c, 0f, 0f, t,
              0f, 0f, c * (1f + boost * 0.06f), 0f, t + boost * 6f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
          satMatrix.postConcat(toneMatrix)
          val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(satMatrix)
          }
          bgCanvas.drawBitmap(bgWork, 0f, 0f, p)
          bgWork.recycle()
          bgWork = enhancedBg
        }

        if (state.bgBlurEnabled && state.bgBlurStrength > 0.02f) {
          val blurredBg = createBokehBlur(bgWork, state.bgBlurStrength)
          bgWork.recycle()
          bgWork = blurredBg
        }

        canvas.drawBitmap(bgWork, 0f, 0f, null)
        bgWork.recycle()
      }
    }

    // Mask out foreground and draw cleanly on top of prepared background
    val fgMasked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val fgPixels = IntArray(w * h)
    foreground.getPixels(fgPixels, 0, w, 0, 0, w, h)
    for (i in fgPixels.indices) {
      val origA = (fgPixels[i] ushr 24) and 0xFF
      val maskA = mask[i].toInt() and 0xFF
      val newA = (origA * maskA) / 255
      fgPixels[i] = (fgPixels[i] and 0x00FFFFFF) or (newA shl 24)
    }
    fgMasked.setPixels(fgPixels, 0, w, 0, 0, w, h)
    canvas.drawBitmap(fgMasked, 0f, 0f, null)
    fgMasked.recycle()
    return out
  }

  private fun createBokehBlur(src: Bitmap, strength: Float): Bitmap {
    val w = src.width
    val h = src.height
    val divisor = (6f + strength.coerceIn(0f, 1f) * 28f).roundToInt().coerceIn(4, 34)
    val downW = max(8, w / divisor)
    val downH = max(8, h / divisor)
    val pass1 = Bitmap.createScaledBitmap(src, downW, downH, true)
    val midW = max(12, (downW * 1.4f).toInt())
    val midH = max(12, (downH * 1.4f).toInt())
    val pass2 = Bitmap.createScaledBitmap(pass1, midW, midH, true)
    pass1.recycle()
    val pass3 = Bitmap.createScaledBitmap(pass2, downW, downH, true)
    pass2.recycle()
    val out = Bitmap.createScaledBitmap(pass3, w, h, true)
    pass3.recycle()
    return out
  }

  private fun applyEdgePreservingFaceRetouch(
    src: Bitmap,
    mask: ByteArray?,
    smoothAmount: Float,
    brightenAmount: Float,
  ): Bitmap {
    val w = src.width
    val h = src.height
    val total = w * h

    // Low-frequency blurred reference for edge-preserving smoothing
    val smoothDivisor = 10
    val small = Bitmap.createScaledBitmap(src, max(16, w / smoothDivisor), max(16, h / smoothDivisor), true)
    val blurred = Bitmap.createScaledBitmap(small, w, h, true)
    small.recycle()

    val srcPx = IntArray(total)
    val blurPx = IntArray(total)
    src.getPixels(srcPx, 0, w, 0, 0, w, h)
    blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
    blurred.recycle()

    val smoothGain = smoothAmount.coerceIn(0f, 1f) * 0.78f
    val brightGain = brightenAmount.coerceIn(0f, 1f) * 24f

    for (i in 0 until total) {
      val fgWeight = if (mask != null) (mask[i].toInt() and 0xFF) / 255f else 1f
      if (fgWeight < 0.05f) continue

      val p = srcPx[i]
      val b = blurPx[i]
      val r = (p ushr 16) and 0xFF
      val g = (p ushr 8) and 0xFF
      val bl = p and 0xFF

      val br = (b ushr 16) and 0xFF
      val bg = (b ushr 8) and 0xFF
      val bb = b and 0xFF

      // Preserve sharp high-contrast edges (eyes, glasses, hair, eyebrows)
      val edgeDiff = (abs(r - br) + abs(g - bg) + abs(bl - bb)) / 3f
      val edgePreserve = (1f - (edgeDiff / 26f)).coerceIn(0f, 1f)
      val blend = smoothGain * edgePreserve * fgWeight

      val lift = brightGain * fgWeight
      val nr = ((r + (br - r) * blend) + lift).roundToInt().coerceIn(0, 255)
      val ng = ((g + (bg - g) * blend) + lift * 0.96f).roundToInt().coerceIn(0, 255)
      val nb = ((bl + (bb - bl) * blend) + lift * 0.90f).roundToInt().coerceIn(0, 255)
      val a = (p ushr 24) and 0xFF
      srcPx[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(srcPx, 0, w, 0, 0, w, h)
    }
  }

  private fun applyAutoEnhance(src: Bitmap, strength: Float): Bitmap {
    val w = src.width
    val h = src.height
    val total = w * h

    // 1. Tone & Vibrance boost via ColorMatrix
    val toned = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    run {
      val c = 1f + strength * 0.16f
      val bright = strength * 6f
      val t = (-0.5f * c + 0.5f) * 255f + bright
      val cm = ColorMatrix().apply { setSaturation(1f + strength * 0.24f) }
      cm.postConcat(
        ColorMatrix(
          floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
      val canvas = Canvas(toned)
      val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(cm)
      }
      canvas.drawBitmap(src, 0f, 0f, p)
    }

    // 2. Unsharp mask clarity
    val small = Bitmap.createScaledBitmap(toned, max(24, w / 3), max(24, h / 3), true)
    val soft = Bitmap.createScaledBitmap(small, w, h, true)
    small.recycle()

    val px = IntArray(total)
    val softPx = IntArray(total)
    toned.getPixels(px, 0, w, 0, 0, w, h)
    soft.getPixels(softPx, 0, w, 0, 0, w, h)
    toned.recycle()
    soft.recycle()

    val sharpen = strength.coerceIn(0f, 1f) * 0.65f
    for (i in 0 until total) {
      val p = px[i]
      val s = softPx[i]
      val a = (p ushr 24) and 0xFF
      val r = (p ushr 16) and 0xFF
      val g = (p ushr 8) and 0xFF
      val b = p and 0xFF

      val sr = (s ushr 16) and 0xFF
      val sg = (s ushr 8) and 0xFF
      val sb = s and 0xFF

      val nr = (r + (r - sr) * sharpen).roundToInt().coerceIn(0, 255)
      val ng = (g + (g - sg) * sharpen).roundToInt().coerceIn(0, 255)
      val nb = (b + (b - sb) * sharpen).roundToInt().coerceIn(0, 255)
      px[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(px, 0, w, 0, 0, w, h)
    }
  }

  private fun applyVignette(bitmap: Bitmap, amount: Float) {
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    val canvas = Canvas(bitmap)
    val radius = max(w, h) * 0.72f
    val alphaEdge = (amount.coerceIn(0f, 1f) * 210f).toInt()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = RadialGradient(
        w / 2f,
        h / 2f,
        radius,
        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alphaEdge, 0, 0, 0)),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP,
      )
    }
    canvas.drawRect(0f, 0f, w, h, paint)
  }

  private fun drawTextStamp(bitmap: Bitmap, state: PhotoEditState) {
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    val canvas = Canvas(bitmap)
    val scale = w / 360f
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = state.textColorHex.toInt()
      textSize = 24f * scale
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    val cx = w / 2f
    val cy = h * state.textPositionY.coerceIn(0.15f, 0.9f)
    val textW = textPaint.measureText(state.overlayText)
    val fm = textPaint.fontMetrics
    val baselineY = cy - (fm.ascent + fm.descent) / 2f
    val padH = 14f * scale
    val padV = 7f * scale
    if (Color.alpha(state.textBgHex.toInt()) > 0) {
      val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = state.textBgHex.toInt() }
      val rect = RectF(
        cx - textW / 2f - padH,
        baselineY + fm.ascent - padV,
        cx + textW / 2f + padH,
        baselineY + fm.descent + padV,
      )
      canvas.drawRoundRect(rect, 10f * scale, 10f * scale, bgPaint)
    }
    canvas.drawText(state.overlayText, cx, baselineY, textPaint)
  }

  private fun buildColorMatrix(state: PhotoEditState): ColorMatrix {
    val matrix = ColorMatrix()

    when (state.filterPreset) {
      PhotoFilterPreset.VIVID -> {
        matrix.postConcat(ColorMatrix().apply { setSaturation(1.38f) })
      }
      PhotoFilterPreset.WARM -> {
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              1.12f, 0f, 0f, 0f, 10f,
              0f, 1.03f, 0f, 0f, 4f,
              0f, 0f, 0.86f, 0f, -8f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.COOL -> {
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              0.88f, 0f, 0f, 0f, -6f,
              0f, 0.98f, 0f, 0f, 2f,
              0f, 0f, 1.18f, 0f, 14f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.BW_NOIR -> {
        matrix.postConcat(ColorMatrix().apply { setSaturation(0f) })
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              1.25f, 0f, 0f, 0f, -20f,
              0f, 1.25f, 0f, 0f, -20f,
              0f, 0f, 1.25f, 0f, -20f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.CINEMA -> {
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              1.12f, 0f, 0f, 0f, -8f,
              0f, 1.04f, 0f, 0f, -2f,
              0f, 0f, 1.08f, 0f, 8f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.FADE -> {
        matrix.postConcat(ColorMatrix().apply { setSaturation(0.78f) })
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              0.88f, 0f, 0f, 0f, 20f,
              0f, 0.88f, 0f, 0f, 18f,
              0f, 0f, 0.88f, 0f, 24f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.GOLDEN -> {
        matrix.postConcat(ColorMatrix().apply { setSaturation(1.18f) })
        matrix.postConcat(
          ColorMatrix(
            floatArrayOf(
              1.18f, 0f, 0f, 0f, 14f,
              0f, 1.06f, 0f, 0f, 6f,
              0f, 0f, 0.80f, 0f, -10f,
              0f, 0f, 0f, 1f, 0f,
            )
          )
        )
      }
      PhotoFilterPreset.ORIGINAL -> Unit
    }

    if (abs(state.saturation - 1.0f) > 0.01f) {
      matrix.postConcat(ColorMatrix().apply { setSaturation(state.saturation) })
    }

    if (abs(state.warmth) > 0.01f) {
      val w = state.warmth * 35f
      matrix.postConcat(
        ColorMatrix(
          floatArrayOf(
            1f, 0f, 0f, 0f, w,
            0f, 1f, 0f, 0f, w * 0.25f,
            0f, 0f, 1f, 0f, -w,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    }

    val c = state.contrast
    val b = state.brightness * 255f
    val translate = (-0.5f * c + 0.5f) * 255f + b
    if (abs(c - 1.0f) > 0.01f || abs(b) > 0.5f) {
      matrix.postConcat(
        ColorMatrix(
          floatArrayOf(
            c, 0f, 0f, 0f, translate,
            0f, c, 0f, 0f, translate,
            0f, 0f, c, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    }

    return matrix
  }

  suspend fun savePhotoToGallery(
    bitmap: Bitmap,
    usePng: Boolean,
  ): Pair<String, String>? = withContext(Dispatchers.IO) {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val ext = if (usePng) "png" else "jpg"
    val mime = if (usePng) "image/png" else "image/jpeg"
    val fileName = "CutFrame_Photo_$stamp.$ext"
    val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    val quality = if (usePng) 100 else 95

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CutFrame")
        put(MediaStore.Images.Media.IS_PENDING, 1)
      }
      val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return@withContext null
      val wrote = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          bitmap.compress(format, quality, out)
        } ?: false
      }.getOrDefault(false)
      if (!wrote) {
        context.contentResolver.delete(uri, null, null)
        return@withContext null
      }
      values.clear()
      values.put(MediaStore.Images.Media.IS_PENDING, 0)
      context.contentResolver.update(uri, values, null, null)
      uri.toString() to fileName
    } else {
      val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "CutFrame").apply {
        mkdirs()
      }
      val outFile = File(dir, fileName)
      FileOutputStream(outFile).use { fos ->
        bitmap.compress(format, quality, fos)
      }
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      uri.toString() to fileName
    }
  }

  suspend fun savePrivateDraftImage(
    projectId: String,
    bitmap: Bitmap,
    fileName: String = "photo_draft.png",
    usePng: Boolean = true,
  ): String = withContext(Dispatchers.IO) {
    val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
    val outFile = File(dir, fileName)
    FileOutputStream(outFile).use { fos ->
      bitmap.compress(
        if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
        if (usePng) 100 else 92,
        fos,
      )
    }
    Uri.fromFile(outFile).toString()
  }

  private fun openUriStream(uri: Uri) = runCatching {
    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
      File(uri.path!!).inputStream()
    } else {
      context.contentResolver.openInputStream(uri)
    }
  }.getOrNull()

  private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val m = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
      else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
  }
}
