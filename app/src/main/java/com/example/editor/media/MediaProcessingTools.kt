package com.example.editor.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class BuiltInAudioItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val durationLabel: String,
  val isSfx: Boolean,
)

object MediaProcessingTools {

  suspend fun extractFreezeFramePng(
    context: Context,
    mediaUriStr: String,
    sourceTimeMs: Long,
    projectId: String,
  ): String? = withContext(Dispatchers.IO) {
    val uri = Uri.parse(mediaUriStr)
    val retriever = MediaMetadataRetriever()
    var bitmap: Bitmap? = null
    try {
      if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
        retriever.setDataSource(uri.path)
      } else {
        retriever.setDataSource(context, uri)
      }
      val timeUs = sourceTimeMs.coerceAtLeast(0L) * 1000L
      bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      val bmp = bitmap ?: return@withContext null
      val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
      val outFile = File(dir, "freeze_${UUID.randomUUID()}.png")
      FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
      }
      Uri.fromFile(outFile).toString()
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { bitmap?.recycle() }
      runCatching { retriever.release() }
    }
  }

  suspend fun extractAudioToM4a(
    context: Context,
    mediaUriStr: String,
    projectId: String,
    trimStartMs: Long,
    trimEndMs: Long,
  ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    try {
      val uri = Uri.parse(mediaUriStr)
      if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
        extractor.setDataSource(uri.path!!)
      } else {
        extractor.setDataSource(context, uri, null)
      }
      var audioTrackIdx = -1
      var audioFormat: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          audioTrackIdx = i
          audioFormat = fmt
          break
        }
      }
      if (audioTrackIdx < 0 || audioFormat == null) {
        return@withContext Result.failure(IllegalStateException("Selected video has no audio track."))
      }

      val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
      val outFile = File(dir, "extracted_${UUID.randomUUID()}.m4a")
      extractor.selectTrack(audioTrackIdx)

      val startUs = trimStartMs.coerceAtLeast(0L) * 1_000L
      val endUs = trimEndMs.coerceAtLeast(trimStartMs + 200L) * 1_000L
      extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

      muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      val muxTrackIdx = muxer.addTrack(audioFormat)
      muxer.start()

      val bufSize = (if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
        audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
      } else 256 * 1024).coerceIn(64 * 1024, 1024 * 1024)
      val buffer = ByteBuffer.allocate(bufSize)
      val info = MediaCodec.BufferInfo()
      var firstPtsUs = -1L
      var lastPtsUs = 0L

      while (true) {
        val sampleSize = extractor.readSampleData(buffer, 0)
        if (sampleSize < 0) break
        val sampleTimeUs = extractor.sampleTime
        if (sampleTimeUs > endUs) break
        if (sampleTimeUs >= startUs) {
          if (firstPtsUs < 0L) firstPtsUs = sampleTimeUs
          info.offset = 0
          info.size = sampleSize
          info.presentationTimeUs = (sampleTimeUs - firstPtsUs).coerceAtLeast(0L)
          lastPtsUs = info.presentationTimeUs
          @Suppress("DEPRECATION")
          info.flags = extractor.sampleFlags
          muxer.writeSampleData(muxTrackIdx, buffer, info)
        }
        extractor.advance()
      }

      muxer.stop()
      muxer.release()
      muxer = null

      val durationMs = ((lastPtsUs / 1000L) + 40L).coerceAtLeast(300L)
      if (!outFile.exists() || outFile.length() == 0L) {
        Result.failure(IllegalStateException("Could not extract audio stream."))
      } else {
        Result.success(Uri.fromFile(outFile).toString() to durationMs)
      }
    } catch (t: Throwable) {
      Result.failure(t)
    } finally {
      runCatching { muxer?.release() }
      runCatching { extractor.release() }
    }
  }

  suspend fun reverseVideoClip(
    context: Context,
    mediaUriStr: String,
    projectId: String,
    trimStartMs: Long,
    trimEndMs: Long,
    onProgress: (Int) -> Unit = {},
  ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    var encoder: MediaCodec? = null
    var muxer: MediaMuxer? = null
    var inputSurface: android.view.Surface? = null
    try {
      val uri = Uri.parse(mediaUriStr)
      if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
        retriever.setDataSource(uri.path)
      } else {
        retriever.setDataSource(context, uri)
      }

      val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
      val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
      val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
      val effectiveW = if (rot == 90 || rot == 270) srcH else srcW
      val effectiveH = if (rot == 90 || rot == 270) srcW else srcH

      val scale = min(1f, 720f / max(effectiveW, effectiveH).coerceAtLeast(1))
      val outW = (((effectiveW * scale).toInt() / 16) * 16).coerceIn(320, 1080)
      val outH = (((effectiveH * scale).toInt() / 16) * 16).coerceIn(320, 1920)

      val spanMs = (trimEndMs - trimStartMs).coerceIn(300L, 60_000L)
      val targetFps = 20
      val maxFrames = 300
      val totalFrames = min(maxFrames, ((spanMs / 1000f) * targetFps).roundToInt().coerceAtLeast(8))
      val frameDurationUs = (spanMs * 1_000L) / totalFrames

      val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, 2_800_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }

      val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
      val outFile = File(dir, "rev_${UUID.randomUUID()}.mp4")

      encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
      encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      inputSurface = encoder.createInputSurface()
      encoder.start()

      muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      var muxTrackIndex = -1
      var muxerStarted = false
      val bufferInfo = MediaCodec.BufferInfo()
      val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
      val destRect = Rect(0, 0, outW, outH)

      fun drainEncoder(endOfStream: Boolean, currentOutPtsUs: Long) {
        if (endOfStream) encoder.signalEndOfInputStream()
        while (true) {
          val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
          when {
            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
              if (!endOfStream) break
            }
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              if (!muxerStarted) {
                muxTrackIndex = muxer.addTrack(encoder.outputFormat)
                muxer.start()
                muxerStarted = true
              }
            }
            outIdx >= 0 -> {
              val encodedData = encoder.getOutputBuffer(outIdx)
              if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                encodedData.position(bufferInfo.offset)
                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                val patchedInfo = MediaCodec.BufferInfo().apply {
                  offset = bufferInfo.offset
                  size = bufferInfo.size
                  flags = bufferInfo.flags
                  presentationTimeUs = currentOutPtsUs
                }
                muxer.writeSampleData(muxTrackIndex, encodedData, patchedInfo)
              }
              encoder.releaseOutputBuffer(outIdx, false)
              if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
          }
        }
      }

      var lastValidBmp: Bitmap? = null
      for (i in 0 until totalFrames) {
        val progressFraction = i.toFloat() / (totalFrames - 1).coerceAtLeast(1)
        val sampleSourceMs = trimEndMs - (progressFraction * spanMs).toLong()
        val timeUs = sampleSourceMs.coerceIn(0L, trimEndMs) * 1_000L
        val rawBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
          retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, outW, outH)
            ?: retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, outW, outH)
        } else {
          retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }

        val drawBmp = rawBmp ?: lastValidBmp
        val canvas: Canvas = inputSurface.lockCanvas(null)
        try {
          canvas.drawColor(Color.BLACK)
          if (drawBmp != null) {
            canvas.drawBitmap(drawBmp, null, destRect, paint)
          }
        } finally {
          inputSurface.unlockCanvasAndPost(canvas)
        }

        if (rawBmp != null) {
          lastValidBmp?.recycle()
          lastValidBmp = rawBmp
        }
        val ptsUs = i * frameDurationUs
        drainEncoder(endOfStream = false, currentOutPtsUs = ptsUs)
        onProgress(((i + 1) * 100) / totalFrames)
      }
      lastValidBmp?.recycle()
      drainEncoder(endOfStream = true, currentOutPtsUs = totalFrames * frameDurationUs)

      if (muxerStarted) muxer.stop()
      if (!outFile.exists() || outFile.length() == 0L) {
        Result.failure(IllegalStateException("Reversed video output was empty."))
      } else {
        Result.success(Uri.fromFile(outFile).toString() to spanMs)
      }
    } catch (t: Throwable) {
      Result.failure(t)
    } finally {
      runCatching { inputSurface?.release() }
      runCatching { encoder?.stop() }
      runCatching { encoder?.release() }
      runCatching { muxer?.release() }
      runCatching { retriever.release() }
    }
  }
}

object AudioSynthesisEngine {

  val musicTracks = listOf(
    BuiltInAudioItem("music_lofi", "Midnight Lo-Fi", "Warm chill chords", "00:12", false),
    BuiltInAudioItem("music_upbeat", "Neon Drive", "Upbeat synth groove", "00:10", false),
    BuiltInAudioItem("music_cinema", "Horizon Pad", "Cinematic ambient swell", "00:12", false),
    BuiltInAudioItem("music_trap", "Urban Pulse", "Tight 808 & hi-hat beat", "00:08", false),
    BuiltInAudioItem("music_acoustic", "Sunbeam Pluck", "Bright acoustic arpeggio", "00:10", false),
  )

  val soundEffects = listOf(
    BuiltInAudioItem("sfx_whoosh", "Whoosh", "Transition sweep", "0.8s", true),
    BuiltInAudioItem("sfx_pop", "Pop", "Crisp UI bubble", "0.3s", true),
    BuiltInAudioItem("sfx_boom", "Bass Drop", "Cinematic sub hit", "1.4s", true),
    BuiltInAudioItem("sfx_chime", "Sparkle Chime", "Bright bell chord", "1.2s", true),
    BuiltInAudioItem("sfx_snap", "Finger Snap", "Percussive transient", "0.3s", true),
    BuiltInAudioItem("sfx_laser", "Laser Zap", "Fast synth sweep", "0.6s", true),
    BuiltInAudioItem("sfx_glitch", "Glitch Hit", "Digital stutter", "0.7s", true),
    BuiltInAudioItem("sfx_riser", "Riser", "Tension build sweep", "1.8s", true),
  )

  suspend fun ensureBuiltInWavUri(context: Context, item: BuiltInAudioItem): Pair<String, Long> =
    withContext(Dispatchers.IO) {
      val dir = File(context.filesDir, "studio_audio").apply { mkdirs() }
      val outFile = File(dir, "${item.id}_v1.wav")
      val sampleRate = 22050
      val durationSec = when (item.id) {
        "music_lofi" -> 12.0f
        "music_upbeat" -> 10.0f
        "music_cinema" -> 12.0f
        "music_trap" -> 8.0f
        "music_acoustic" -> 10.0f
        "sfx_whoosh" -> 0.8f
        "sfx_pop" -> 0.35f
        "sfx_boom" -> 1.4f
        "sfx_chime" -> 1.2f
        "sfx_snap" -> 0.35f
        "sfx_laser" -> 0.6f
        "sfx_glitch" -> 0.7f
        "sfx_riser" -> 1.8f
        else -> 1.0f
      }
      if (!outFile.exists() || outFile.length() < 128L) {
        val samples = synthesizeSamples(item.id, sampleRate, durationSec)
        writeWavFile(outFile, samples, sampleRate)
      }
      Uri.fromFile(outFile).toString() to (durationSec * 1000L).toLong()
    }

  private fun synthesizeSamples(id: String, sampleRate: Int, durationSec: Float): ShortArray {
    val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    val out = ShortArray(count)
    val rnd = Random(id.hashCode())

    for (i in 0 until count) {
      val t = i.toFloat() / sampleRate
      val norm = i.toFloat() / count.toFloat()
      val v: Float = when (id) {
        "music_lofi" -> {
          val bar = (t / 2.0f).toInt() % 4
          val chordFreqs = when (bar) {
            0 -> floatArrayOf(261.63f, 329.63f, 392.0f, 493.88f)
            1 -> floatArrayOf(220.0f, 261.63f, 329.63f, 392.0f)
            2 -> floatArrayOf(174.61f, 220.0f, 261.63f, 329.63f)
            else -> floatArrayOf(196.0f, 246.94f, 293.66f, 349.23f)
          }
          val beatT = t % 0.5f
          val kick = sin(2f * PI.toFloat() * (110f * exp(-beatT * 18f) + 45f) * beatT) * exp(-beatT * 11f) * 0.42f
          val chord = chordFreqs.sumOf { f -> sin(2.0 * PI * f * t) }.toFloat() * 0.14f
          val env = min(1f, min(t / 0.25f, (durationSec - t) / 0.4f))
          (chord + kick) * env
        }
        "music_upbeat" -> {
          val step = (t / 0.25f).toInt() % 8
          val bassNotes = floatArrayOf(130.81f, 130.81f, 164.81f, 196.0f, 174.61f, 174.61f, 196.0f, 220.0f)
          val f = bassNotes[step]
          val subT = t % 0.25f
          val bass = sin(2f * PI.toFloat() * f * t) * exp(-subT * 4.5f) * 0.4f
          val arp = sin(2f * PI.toFloat() * (f * 3f) * t) * exp(-subT * 7f) * 0.22f
          val kickT = t % 0.5f
          val kick = sin(2f * PI.toFloat() * (130f * exp(-kickT * 22f) + 48f) * kickT) * exp(-kickT * 12f) * 0.45f
          (bass + arp + kick) * min(1f, (durationSec - t) / 0.3f)
        }
        "music_cinema" -> {
          val swell = sin(PI.toFloat() * norm)
          val pad = (sin(2f * PI.toFloat() * 110f * t) * 0.35f +
            sin(2f * PI.toFloat() * 164.81f * t) * 0.28f +
            sin(2f * PI.toFloat() * 220f * t) * 0.22f +
            sin(2f * PI.toFloat() * 329.63f * t) * 0.15f)
          pad * swell * 0.72f
        }
        "music_trap" -> {
          val beatT = t % 0.5f
          val kick = sin(2f * PI.toFloat() * (140f * exp(-beatT * 20f) + 42f) * beatT) * exp(-beatT * 6.5f) * 0.58f
          val hatT = t % 0.125f
          val hat = (rnd.nextFloat() * 2f - 1f) * exp(-hatT * 48f) * 0.22f
          val bell = if ((t / 0.5f).toInt() % 2 == 0) {
            sin(2f * PI.toFloat() * 523.25f * t) * exp(-beatT * 8f) * 0.18f
          } else 0f
          (kick + hat + bell) * min(1f, (durationSec - t) / 0.25f)
        }
        "music_acoustic" -> {
          val noteIdx = (t / 0.2f).toInt() % 6
          val notes = floatArrayOf(261.63f, 329.63f, 392.0f, 523.25f, 392.0f, 329.63f)
          val noteT = t % 0.2f
          val f = notes[noteIdx]
          val pluck = (sin(2f * PI.toFloat() * f * t) + 0.35f * sin(4f * PI.toFloat() * f * t)) * exp(-noteT * 7.5f) * 0.45f
          pluck * min(1f, (durationSec - t) / 0.3f)
        }
        "sfx_whoosh" -> {
          val env = sin(PI.toFloat() * norm)
          val noise = (rnd.nextFloat() * 2f - 1f) * 0.5f
          val sweep = sin(2f * PI.toFloat() * (140f + 560f * env) * t) * 0.25f
          (noise + sweep) * env * 0.8f
        }
        "sfx_pop" -> {
          val freq = 320f + 580f * exp(-t * 18f)
          sin(2f * PI.toFloat() * freq * t) * exp(-t * 18f) * 0.85f
        }
        "sfx_boom" -> {
          val freq = 140f * exp(-t * 4.5f) + 38f
          val sub = sin(2f * PI.toFloat() * freq * t) * exp(-t * 2.4f) * 0.85f
          val transient = (rnd.nextFloat() * 2f - 1f) * exp(-t * 28f) * 0.35f
          sub + transient
        }
        "sfx_chime" -> {
          val c1 = sin(2f * PI.toFloat() * 1046.5f * t)
          val c2 = sin(2f * PI.toFloat() * 1318.5f * t)
          val c3 = sin(2f * PI.toFloat() * 1567.98f * t)
          (c1 + c2 + c3) * 0.28f * exp(-t * 3.2f)
        }
        "sfx_snap" -> {
          val click = (rnd.nextFloat() * 2f - 1f) * exp(-t * 45f) * 0.65f
          val body = sin(2f * PI.toFloat() * 1400f * t) * exp(-t * 36f) * 0.45f
          click + body
        }
        "sfx_laser" -> {
          val freq = 1800f * exp(-t * 6.5f) + 180f
          sin(2f * PI.toFloat() * freq * t) * exp(-t * 4f) * 0.75f
        }
        "sfx_glitch" -> {
          val gate = if ((t * 24f).toInt() % 2 == 0) 1f else 0.15f
          val tone = sin(2f * PI.toFloat() * (220f + ((t * 30f).toInt() % 5) * 180f) * t)
          val nz = (rnd.nextFloat() * 2f - 1f) * 0.4f
          (tone * 0.5f + nz) * gate * (1f - norm)
        }
        "sfx_riser" -> {
          val freq = 120f + norm * norm * 1400f
          val tone = sin(2f * PI.toFloat() * freq * t) * 0.5f
          val air = (rnd.nextFloat() * 2f - 1f) * 0.35f
          (tone + air) * norm * (1f - max(0f, (norm - 0.92f) / 0.08f))
        }
        else -> 0f
      }
      out[i] = (v.coerceIn(-0.98f, 0.98f) * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
    val dataBytes = samples.size * 2
    val totalDataLen = dataBytes + 36
    RandomAccessFile(file, "rw").use { raf ->
      raf.setLength(0L)
      val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(totalDataLen)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(16) // PCM chunk size
        putShort(1.toShort()) // PCM format
        putShort(1.toShort()) // mono
        putInt(sampleRate)
        putInt(sampleRate * 2)
        putShort(2.toShort())
        putShort(16.toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(dataBytes)
      }.array()
      raf.write(header)
      val pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
      samples.forEach { pcm.putShort(it) }
      raf.write(pcm.array())
    }
  }
}

class VoiceoverRecorder(private val context: Context) {
  private var recorder: MediaRecorder? = null
  private var outputFile: File? = null

  fun start(projectId: String): Result<File> {
    stopAndDiscard()
    return runCatching {
      val dir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
      val file = File(dir, "vo_${UUID.randomUUID()}.m4a")
      val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
      rec.setAudioSource(MediaRecorder.AudioSource.MIC)
      rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      rec.setAudioSamplingRate(44100)
      rec.setAudioEncodingBitRate(128000)
      rec.setOutputFile(file.absolutePath)
      rec.prepare()
      rec.start()
      recorder = rec
      outputFile = file
      file
    }.onFailure {
      stopAndDiscard()
    }
  }

  fun readNormalizedAmplitude(): Float {
    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
    return (amp / 22000f).coerceIn(0.05f, 1.0f)
  }

  fun stopAndCommit(): File? {
    val rec = recorder ?: return null
    val file = outputFile
    recorder = null
    outputFile = null
    return runCatching {
      rec.stop()
      rec.release()
      file?.takeIf { it.exists() && it.length() > 256L }
    }.getOrElse {
      runCatching { rec.release() }
      runCatching { file?.delete() }
      null
    }
  }

  fun stopAndDiscard() {
    val rec = recorder
    val file = outputFile
    recorder = null
    outputFile = null
    runCatching { rec?.stop() }
    runCatching { rec?.release() }
    runCatching { file?.delete() }
  }
}
