package com.example.editor.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ExtractedAssetMeta(
  val durationMs: Long,
  val isVideo: Boolean,
  val isAudio: Boolean,
  val width: Int,
  val height: Int,
)

class MediaAssetExtractor(private val context: Context) {

  @OptIn(ExperimentalCoroutinesApi::class)
  private val frameDispatcher = Dispatchers.IO.limitedParallelism(2)

  private val thumbnailCache = object : LruCache<String, ImageBitmap>(180) {}
  private val waveformCache = object : LruCache<String, List<Float>>(48) {}

  suspend fun inspectAsset(uri: Uri, hintIsAudio: Boolean = false): ExtractedAssetMeta =
    withContext(Dispatchers.IO) {
      val mime = context.contentResolver.getType(uri).orEmpty()
      if (!hintIsAudio && mime.startsWith("image/")) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
          context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
          }
        }
        return@withContext ExtractedAssetMeta(
          durationMs = 5_000L,
          isVideo = false,
          isAudio = false,
          width = opts.outWidth.coerceAtLeast(1080),
          height = opts.outHeight.coerceAtLeast(1920),
        )
      }

      val retriever = MediaMetadataRetriever()
      try {
        setRetrieverSource(retriever, uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
          ?.toLongOrNull()
          ?.coerceAtLeast(300L) ?: 5_000L
        val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
        val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
          ?.toIntOrNull() ?: 1080
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
          ?.toIntOrNull() ?: 1920

        ExtractedAssetMeta(
          durationMs = durationMs,
          isVideo = hasVideo && !hintIsAudio,
          isAudio = hasAudio || hintIsAudio || mime.startsWith("audio/"),
          width = width,
          height = height,
        )
      } catch (_: Throwable) {
        ExtractedAssetMeta(
          durationMs = 5_000L,
          isVideo = !hintIsAudio && !mime.startsWith("image/"),
          isAudio = hintIsAudio || mime.startsWith("audio/"),
          width = 1080,
          height = 1920,
        )
      } finally {
        runCatching { retriever.release() }
      }
    }

  suspend fun getVideoFrame(
    uriString: String,
    timeMs: Long,
    isImage: Boolean = false,
  ): ImageBitmap? {
    val quantizedMs = if (isImage) 0L else (timeMs / 250L) * 250L
    val key = "$uriString@$quantizedMs"
    thumbnailCache.get(key)?.let { return it }

    return withContext(frameDispatcher) {
      thumbnailCache.get(key)?.let { return@withContext it }
      val uri = Uri.parse(uriString)
      val bitmap: Bitmap? = if (isImage) {
        decodeSampledBitmap(uri, 160, 160)
      } else {
        extractScaledVideoFrame(uri, quantizedMs)
      }
      val imageBitmap = bitmap?.asImageBitmap()
      if (imageBitmap != null) {
        thumbnailCache.put(key, imageBitmap)
      }
      imageBitmap
    }
  }

  suspend fun getAudioWaveform(
    uriString: String,
    bucketCount: Int = 72,
  ): List<Float> {
    val key = "$uriString#$bucketCount"
    waveformCache.get(key)?.let { return it }

    return withContext(frameDispatcher) {
      waveformCache.get(key)?.let { return@withContext it }
      val peaks = extractRealPcmWaveform(Uri.parse(uriString), bucketCount)
      waveformCache.put(key, peaks)
      peaks
    }
  }

  suspend fun findPeakTimestampMs(
    uriString: String,
    trimStartMs: Long,
    trimEndMs: Long,
  ): Long = withContext(frameDispatcher) {
    val peaks = getAudioWaveform(uriString, bucketCount = 72)
    if (peaks.isEmpty()) return@withContext trimStartMs
    val spanMs = (trimEndMs - trimStartMs).coerceAtLeast(100L)
    val maxIdx = peaks.indices.maxByOrNull { peaks[it] } ?: 0
    val frac = maxIdx.toFloat() / peaks.size.coerceAtLeast(1).toFloat()
    trimStartMs + (spanMs * frac).toLong()
  }

  suspend fun createColorCanvasAsset(
    projectId: String,
    topColor: Int,
    bottomColor: Int,
    widthPx: Int = 1080,
    heightPx: Int = 1920,
  ): String = withContext(Dispatchers.IO) {
    val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
    val outFile = File(dir, "canvas_${UUID.randomUUID()}.png")
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        0f,
        0f,
        widthPx.toFloat(),
        heightPx.toFloat(),
        topColor,
        bottomColor,
        Shader.TileMode.CLAMP,
      )
    }
    canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
    FileOutputStream(outFile).use { fos ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
    }
    bitmap.recycle()
    Uri.fromFile(outFile).toString()
  }

  private fun setRetrieverSource(retriever: MediaMetadataRetriever, uri: Uri) {
    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
      retriever.setDataSource(uri.path)
    } else {
      retriever.setDataSource(context, uri)
    }
  }

  private fun extractScaledVideoFrame(uri: Uri, timeMs: Long): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
      setRetrieverSource(retriever, uri)
      val timeUs = timeMs.coerceAtLeast(0L) * 1000L
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(
          timeUs,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          160,
          160,
        )
      } else {
        val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: return null
        val ratio = min(160f / raw.width.coerceAtLeast(1), 160f / raw.height.coerceAtLeast(1))
        val targetW = max(1, (raw.width * ratio).toInt())
        val targetH = max(1, (raw.height * ratio).toInt())
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled != raw) raw.recycle()
        scaled
      }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun decodeSampledBitmap(uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
    return runCatching {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, boundsOpts)
      }
      var inSampleSize = 1
      if (boundsOpts.outHeight > reqHeight || boundsOpts.outWidth > reqWidth) {
        val halfH = boundsOpts.outHeight / 2
        val halfW = boundsOpts.outWidth / 2
        while (halfH / inSampleSize >= reqHeight && halfW / inSampleSize >= reqWidth) {
          inSampleSize *= 2
        }
      }
      val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
      context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
      }
    }.getOrNull()
  }

  private fun extractRealPcmWaveform(uri: Uri, bucketCount: Int): List<Float> {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    return try {
      if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
        extractor.setDataSource(uri.path!!)
      } else {
        extractor.setDataSource(context, uri, null)
      }
      var audioTrackIndex = -1
      var format: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val trackFormat = extractor.getTrackFormat(i)
        val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          audioTrackIndex = i
          format = trackFormat
          break
        }
      }
      if (audioTrackIndex < 0 || format == null) {
        return List(bucketCount) { 0.25f }
      }
      extractor.selectTrack(audioTrackIndex)
      val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
        format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(100_000L)
      } else {
        5_000_000L
      }
      val mime = format.getString(MediaFormat.KEY_MIME)!!
      val amplitudes = FloatArray(bucketCount)
      val stepUs = (durationUs / bucketCount.coerceAtLeast(1)).coerceAtLeast(1_000L)

      if (mime.equals("audio/raw", ignoreCase = true)) {
        val rawBuf = java.nio.ByteBuffer.allocate(16 * 1024)
        for (bucket in 0 until bucketCount) {
          extractor.seekTo(bucket * stepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
          rawBuf.clear()
          val size = extractor.readSampleData(rawBuf, 0)
          var peak = 0.08f
          if (size > 1) {
            rawBuf.position(0)
            rawBuf.limit(size)
            val shorts = rawBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            while (shorts.hasRemaining()) {
              val s = abs(shorts.get().toInt()) / 32768f
              if (s > peak) peak = s
            }
          }
          amplitudes[bucket] = peak.coerceIn(0.08f, 1.0f)
        }
        val maxPeak = amplitudes.maxOrNull()?.coerceAtLeast(0.15f) ?: 1f
        return amplitudes.map { (it / maxPeak).coerceIn(0.1f, 1.0f) }
      }

      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(format, null, null, 0)
      codec.start()

      val bufferInfo = MediaCodec.BufferInfo()

      for (bucket in 0 until bucketCount) {
        val targetUs = bucket * stepUs
        extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        codec.flush()

        var bucketPeak = 0f
        var samplesRead = 0
        var attempts = 0
        while (samplesRead < 2 && attempts < 8) {
          attempts++
          val inIdx = codec.dequeueInputBuffer(2_000L)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx) ?: break
            val size = extractor.readSampleData(inBuf, 0)
            if (size < 0) {
              codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            } else {
              codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
          val outIdx = codec.dequeueOutputBuffer(bufferInfo, 2_000L)
          if (outIdx >= 0) {
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && bufferInfo.size > 0) {
              outBuf.position(bufferInfo.offset)
              outBuf.limit(bufferInfo.offset + bufferInfo.size)
              val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
              while (shorts.hasRemaining()) {
                val sample = abs(shorts.get().toInt()) / 32768f
                if (sample > bucketPeak) bucketPeak = sample
              }
              samplesRead++
            }
            codec.releaseOutputBuffer(outIdx, false)
          }
        }
        amplitudes[bucket] = bucketPeak.coerceIn(0.08f, 1.0f)
      }

      val maxPeak = amplitudes.maxOrNull()?.coerceAtLeast(0.15f) ?: 1f
      amplitudes.map { (it / maxPeak).coerceIn(0.1f, 1.0f) }
    } catch (_: Throwable) {
      List(bucketCount) { 0.28f }
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      runCatching { extractor.release() }
    }
  }
}
