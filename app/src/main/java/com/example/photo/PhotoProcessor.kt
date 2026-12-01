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
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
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
   * Uses ML Kit Selfie Segmentation for people/portraits, and falls back to border-palette
   * saliency segmentation when no human subject is detected so AI Bg Removal works on any photo.
   */
  suspend fun extractForegroundMask(source: Bitmap): ByteArray = withContext(Dispatchers.Default) {
    val w = source.width
    val h = source.height
    val mlKitMask = runMlKitSelfieMask(source)
    if (mlKitMask != null) {
      var fgCount = 0
      for (b in mlKitMask) {
        if ((b.toInt() and 0xFF) >= 128) fgCount++
      }
      val coverage = fgCount.toFloat() / (w * h).coerceAtLeast(1)
      if (coverage in 0.03f..0.96f) {
        return@withContext mlKitMask
      }
    }
    computeBorderSaliencyMask(source)
  }

  private suspend fun runMlKitSelfieMask(source: Bitmap): ByteArray? = suspendCancellableCoroutine { cont ->
    val options = SelfieSegmenterOptions.Builder()
      .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
      .enableRawSizeMask()
      .build()
    val segmenter = Segmentation.getClient(options)
    val image = InputImage.fromBitmap(source, 0)
    segmenter.process(image)
      .addOnSuccessListener { mask ->
        val maskW = mask.width
        val maskH = mask.height
        val buffer: ByteBuffer = mask.buffer
        buffer.rewind()
        val floats = FloatArray(maskW * maskH)
        buffer.asFloatBuffer().get(floats)
        val srcW = source.width
        val srcH = source.height
        val out = ByteArray(srcW * srcH)
        for (y in 0 until srcH) {
          val my = ((y.toFloat() / srcH) * maskH).toInt().coerceIn(0, maskH - 1)
          for (x in 0 until srcW) {
            val mx = ((x.toFloat() / srcW) * maskW).toInt().coerceIn(0, maskW - 1)
            val conf = floats[my * maskW + mx]
            // Smooth ramp around 0.48 threshold for natural feathered edges
            val alpha = (((conf - 0.35f) / 0.30f).coerceIn(0f, 1f) * 255f).toInt()
            out[y * srcW + x] = alpha.toByte()
          }
        }
        segmenter.close()
        if (cont.isActive) cont.resume(out)
      }
      .addOnFailureListener {
        segmenter.close()
        if (cont.isActive) cont.resume(null)
      }
  }

  private fun computeBorderSaliencyMask(source: Bitmap): ByteArray {
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    // Sample border strips to estimate background color distribution
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var borderCount = 0L
    val margin = max(4, min(w, h) / 18)
    for (y in 0 until h) {
      val rowOffset = y * w
      for (x in 0 until w) {
        if (x < margin || x >= w - margin || y < margin || y >= h - margin) {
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

    // Compute color distance + center-weighted prior
    val out = ByteArray(w * h)
    val halfW = w / 2f
    val halfH = h / 2f
    for (y in 0 until h) {
      val dy = (y - halfH) / halfH
      val rowOffset = y * w
      for (x in 0 until w) {
        val dx = (x - halfW) / halfW
        val distFromCenter = sqrt(dx * dx + dy * dy).coerceIn(0f, 1.4f)
        val c = pixels[rowOffset + x]
        val dr = Color.red(c) - bgR
        val dg = Color.green(c) - bgG
        val db = Color.blue(c) - bgB
        val colorDist = sqrt(dr * dr + dg * dg + db * db)
        val centerBonus = (1f - distFromCenter * 0.55f).coerceAtLeast(0f) * 32f
        val score = colorDist + centerBonus
        val alpha = (((score - 44f) / 36f).coerceIn(0f, 1f) * 255f).toInt()
        out[rowOffset + x] = alpha.toByte()
      }
    }
    return out
  }

  suspend fun renderBitmap(
    source: Bitmap,
    foregroundMask: ByteArray?,
    state: PhotoEditState,
    includeOverlayText: Boolean = true,
  ): Bitmap = withContext(Dispatchers.Default) {
    val w = source.width
    val h = source.height

    // 1. Color Matrix (Filter + Retouch Adjustments) on source
    val adjusted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    run {
      val canvas = Canvas(adjusted)
      val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
      paint.colorFilter = ColorMatrixColorFilter(buildColorMatrix(state))
      canvas.drawBitmap(source, 0f, 0f, paint)
    }

    // 2. Soft Glow / Portrait Retouch
    val retouched = if (state.softGlow > 0.02f) {
      applySoftGlow(adjusted, state.softGlow).also { adjusted.recycle() }
    } else {
      adjusted
    }

    // 3. Background Removal / Replacement
    val composited = if (state.bgRemoved && foregroundMask != null &&
      foregroundMask.size == w * h && state.bgMode != BgReplaceMode.KEEP_ORIGINAL
    ) {
      compositeWithMask(retouched, foregroundMask, state.bgMode).also { retouched.recycle() }
    } else {
      retouched
    }

    // 4. Vignette
    if (state.vignette > 0.02f && (!state.bgRemoved || state.bgMode != BgReplaceMode.TRANSPARENT)) {
      applyVignette(composited, state.vignette)
    }

    // 5. Rotation & Flip
    val transformed = if (state.rotationDegrees != 0f || state.flipHorizontal) {
      val m = Matrix().apply {
        if (state.flipHorizontal) postScale(-1f, 1f, w / 2f, h / 2f)
        if (state.rotationDegrees != 0f) postRotate(state.rotationDegrees)
      }
      Bitmap.createBitmap(composited, 0, 0, composited.width, composited.height, m, true).also {
        if (it != composited) composited.recycle()
      }
    } else {
      composited
    }

    // 6. Optional Text Overlay
    if (includeOverlayText && state.overlayText.isNotBlank()) {
      drawTextStamp(transformed, state)
    }

    transformed
  }

  private fun compositeWithMask(
    fgSource: Bitmap,
    mask: ByteArray,
    bgMode: BgReplaceMode,
  ): Bitmap {
    val w = fgSource.width
    val h = fgSource.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)

    // Draw replacement background layer
    when (bgMode) {
      BgReplaceMode.TRANSPARENT, BgReplaceMode.KEEP_ORIGINAL -> Unit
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
      BgReplaceMode.BLUR_BG -> {
        // Fast downscale-upscale Gaussian-like blur on background copy
        val downW = max(12, w / 16)
        val downH = max(12, h / 16)
        val tiny = Bitmap.createScaledBitmap(fgSource, downW, downH, true)
        val blurred = Bitmap.createScaledBitmap(tiny, w, h, true)
        tiny.recycle()
        canvas.drawBitmap(blurred, 0f, 0f, null)
        blurred.recycle()
      }
    }

    // Apply alpha mask to foreground pixels
    val fgMasked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    fgSource.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
      val origA = (pixels[i] ushr 24) and 0xFF
      val maskA = mask[i].toInt() and 0xFF
      val newA = (origA * maskA) / 255
      pixels[i] = (pixels[i] and 0x00FFFFFF) or (newA shl 24)
    }
    fgMasked.setPixels(pixels, 0, w, 0, 0, w, h)
    canvas.drawBitmap(fgMasked, 0f, 0f, null)
    fgMasked.recycle()
    return out
  }

  private fun applySoftGlow(src: Bitmap, amount: Float): Bitmap {
    val w = src.width
    val h = src.height
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val downW = max(16, w / 10)
    val downH = max(16, h / 10)
    val small = Bitmap.createScaledBitmap(src, downW, downH, true)
    val soft = Bitmap.createScaledBitmap(small, w, h, true)
    small.recycle()
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      alpha = (amount.coerceIn(0f, 1f) * 140f).toInt()
      xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    canvas.drawBitmap(soft, 0f, 0f, paint)
    soft.recycle()
    return out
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

    // Base preset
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

    // Saturation
    if (abs(state.saturation - 1.0f) > 0.01f) {
      matrix.postConcat(ColorMatrix().apply { setSaturation(state.saturation) })
    }

    // Warmth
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

    // Contrast & Brightness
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
