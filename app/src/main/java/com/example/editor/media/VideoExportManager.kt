package com.example.editor.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.editor.model.ClipKind
import com.example.editor.model.ExportState
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TrackType
import com.example.editor.model.VideoFilterPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(UnstableApi::class)
class VideoExportManager(private val context: Context) {

  private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
  val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

  private var activeTransformer: Transformer? = null
  private val mainHandler = Handler(Looper.getMainLooper())
  private var progressRunnable: Runnable? = null
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  fun startExport(project: TimelineProject) {
    val mainTrack = project.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO }
    val visualClips = mainTrack?.clips.orEmpty().sortedBy { it.timelineStartMs }
    if (visualClips.isEmpty()) {
      _exportState.value = ExportState.Failed("Add at least one video or photo clip to the Main track before exporting.")
      return
    }

    cancelExport()
    _exportState.value = ExportState.Exporting(0)

    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "CutFrame_$timestamp.mp4"
    val tempOutFile = File(context.cacheDir, "export_$timestamp.mp4")
    if (tempOutFile.exists()) tempOutFile.delete()

    val (outWidth, outHeight) = computeTargetResolution(project)

    try {
      val mainEditedItems = visualClips.map { clip ->
        buildVisualEditedItem(
          clip = clip,
          trackMuted = mainTrack?.isMuted == true,
          fps = project.fps,
        )
      }

      // Force audio track on mainSequence when main clips mix silent images/muted clips with audio clips
      val hasAnyAudioInMain = mainEditedItems.any { !it.removeAudio }
      val mainSeqBuilder = EditedMediaItemSequence.withAudioAndVideoFrom(mainEditedItems).buildUpon()
      if (hasAnyAudioInMain) {
        mainSeqBuilder.experimentalSetForceAudioTrack(true)
      }
      val mainSequence = mainSeqBuilder.build()
      val sequences = mutableListOf(mainSequence)

      // Add unmuted audio tracks with gap alignment for timelineStartMs offsets
      val audioTracks = project.tracks.filter { it.type == TrackType.AUDIO && !it.isMuted }
      audioTracks.forEach { track ->
        val validAudioClips = track.clips
          .sortedBy { it.timelineStartMs }
          .filter { !it.mediaUri.isNullOrBlank() && !it.isMuted && it.volume > 0.01f }

        if (validAudioClips.isNotEmpty()) {
          val seqBuilder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
          var cursorMs = 0L
          validAudioClips.forEach { audioClip ->
            val gapMs = (audioClip.timelineStartMs - cursorMs).coerceAtLeast(0L)
            if (gapMs > 20L) {
              seqBuilder.addGap(gapMs * 1_000L)
            }
            val safeEnd = audioClip.trimEndMs.coerceAtMost(audioClip.sourceDurationMs)
            val safeStart = audioClip.trimStartMs.coerceIn(0L, (safeEnd - 100L).coerceAtLeast(0L))
            val mediaItem = MediaItem.Builder()
              .setUri(Uri.parse(audioClip.mediaUri))
              .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                  .setStartPositionMs(safeStart)
                  .setEndPositionMs(safeEnd)
                  .build()
              )
              .build()
            val itemBuilder = EditedMediaItem.Builder(mediaItem)
              .setRemoveVideo(true)
              .setDurationUs((safeEnd - safeStart).coerceAtLeast(100L) * 1_000L)
              .setEffects(createAudioEffects(audioClip.volume))
            if (abs(audioClip.speed - 1.0f) > 0.02f) {
              itemBuilder.setSpeed(ConstantSpeedProvider(audioClip.speed))
            }
            seqBuilder.addItem(itemBuilder.build())
            cursorMs = audioClip.timelineEndMs
          }
          sequences.add(seqBuilder.build())
        }
      }

      // Global Presentation + Dynamic Text & Sticker OverlayEffect
      val globalVideoEffects = mutableListOf<Effect>(
        Presentation.createForWidthAndHeight(
          outWidth,
          outHeight,
          Presentation.LAYOUT_SCALE_TO_FIT,
        )
      )

      val overlayClips = project.tracks
        .filter {
          (it.type == TrackType.TEXT || it.type == TrackType.STICKER || it.type == TrackType.EFFECT) && it.isVisible
        }
        .flatMap { it.clips }

      if (overlayClips.isNotEmpty()) {
        val dynamicOverlay = createDynamicOverlayEffect(overlayClips, outWidth, outHeight)
        globalVideoEffects.add(OverlayEffect(listOf(dynamicOverlay)))
      }

      val composition = Composition.Builder(sequences)
        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        .setEffects(
          androidx.media3.transformer.Effects(
            emptyList(),
            globalVideoEffects,
          )
        )
        .build()

      val transformer = Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .setMaxDelayBetweenMuxerSamplesMs(C.TIME_UNSET)
        .addListener(
          object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
              stopProgressPolling()
              ioScope.launch {
                val publishedUri = publishExportedMp4(tempOutFile, fileName)
                withContext(Dispatchers.Main) {
                  if (publishedUri != null) {
                    _exportState.value = ExportState.Completed(publishedUri.toString(), fileName)
                  } else {
                    _exportState.value = ExportState.Failed("Could not save exported MP4 to gallery.")
                  }
                }
              }
            }

            override fun onError(
              composition: Composition,
              exportResult: ExportResult,
              exportException: ExportException,
            ) {
              stopProgressPolling()
              tempOutFile.delete()
              _exportState.value = ExportState.Failed(
                exportException.localizedMessage ?: "Hardware export failed (${exportException.errorCodeName})."
              )
            }
          }
        )
        .build()

      activeTransformer = transformer
      transformer.start(composition, tempOutFile.absolutePath)
      startProgressPolling(transformer)
    } catch (t: Throwable) {
      stopProgressPolling()
      _exportState.value = ExportState.Failed(t.localizedMessage ?: "Failed to prepare export.")
    }
  }

  fun cancelExport() {
    stopProgressPolling()
    runCatching { activeTransformer?.cancel() }
    activeTransformer = null
    if (_exportState.value is ExportState.Exporting) {
      _exportState.value = ExportState.Idle
    }
  }

  fun resetState() {
    _exportState.value = ExportState.Idle
  }

  private fun startProgressPolling(transformer: Transformer) {
    val holder = ProgressHolder()
    val runnable = object : Runnable {
      override fun run() {
        val state = transformer.getProgress(holder)
        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
          _exportState.value = ExportState.Exporting(holder.progress.coerceIn(0, 99))
        }
        if (state != Transformer.PROGRESS_STATE_NOT_STARTED && _exportState.value is ExportState.Exporting) {
          mainHandler.postDelayed(this, 200L)
        }
      }
    }
    progressRunnable = runnable
    mainHandler.postDelayed(runnable, 150L)
  }

  private fun stopProgressPolling() {
    progressRunnable?.let { mainHandler.removeCallbacks(it) }
    progressRunnable = null
  }

  private fun buildVisualEditedItem(
    clip: TimelineClip,
    trackMuted: Boolean,
    fps: Int,
  ): EditedMediaItem {
    val uriStr = clip.mediaUri ?: ""
    val uri = Uri.parse(uriStr)

    val mediaItem = if (clip.kind == ClipKind.IMAGE) {
      val imageMime = inferImageMimeType(uriStr)
      MediaItem.Builder()
        .setUri(uri)
        .setMimeType(imageMime)
        .setImageDurationMs(clip.effectiveDurationMs)
        .build()
    } else {
      val safeEnd = clip.trimEndMs.coerceAtMost(clip.sourceDurationMs)
      val safeStart = clip.trimStartMs.coerceIn(0L, (safeEnd - 100L).coerceAtLeast(0L))
      MediaItem.Builder()
        .setUri(uri)
        .setClippingConfiguration(
          MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(safeStart)
            .setEndPositionMs(safeEnd)
            .build()
        )
        .build()
    }

    val videoEffects = mutableListOf<Effect>()
    if (clip.rotationDegrees != 0f || clip.flipHorizontal) {
      val builder = ScaleAndRotateTransformation.Builder()
        .setRotationDegrees(-clip.rotationDegrees)
      if (clip.flipHorizontal) {
        builder.setScale(-1f, 1f)
      }
      videoEffects.add(builder.build())
    }
    when (clip.filterPreset) {
      VideoFilterPreset.BW_MONO -> videoEffects.add(RgbFilter.createGrayscaleFilter())
      VideoFilterPreset.WARM_FILM -> videoEffects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            1.12f, 0f, 0f, 0f,
            0f, 1.03f, 0f, 0f,
            0f, 0f, 0.86f, 0f,
            0.03f, 0.01f, 0f, 1f,
          )
        }
      )
      VideoFilterPreset.COOL_NOIR -> videoEffects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            0.88f, 0f, 0f, 0f,
            0f, 0.98f, 0f, 0f,
            0f, 0f, 1.16f, 0f,
            0f, 0f, 0.03f, 1f,
          )
        }
      )
      VideoFilterPreset.VIVID -> videoEffects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            1.14f, 0f, 0f, 0f,
            0f, 1.12f, 0f, 0f,
            0f, 0f, 1.14f, 0f,
            -0.05f, -0.05f, -0.05f, 1f,
          )
        }
      )
      else -> Unit
    }

    val removeAudio = clip.kind == ClipKind.IMAGE || !clip.sourceHasAudio || trackMuted || clip.isMuted || clip.volume <= 0.01f
    val audioProcessors = if (!removeAudio) {
      createAudioEffects(clip.volume).audioProcessors
    } else {
      emptyList()
    }

    val builder = EditedMediaItem.Builder(mediaItem)
      .setRemoveAudio(removeAudio)
      .setEffects(androidx.media3.transformer.Effects(audioProcessors, videoEffects))

    if (clip.kind == ClipKind.IMAGE) {
      builder.setDurationUs(clip.sourceSpanMs.coerceAtLeast(100L) * 1_000L)
      builder.setFrameRate(fps)
    }

    if (clip.kind == ClipKind.VIDEO && abs(clip.speed - 1.0f) > 0.02f) {
      builder.setSpeed(ConstantSpeedProvider(clip.speed))
    }

    return builder.build()
  }

  private fun inferImageMimeType(uriStr: String): String {
    val lower = uriStr.lowercase(Locale.US)
    return when {
      lower.endsWith(".png") -> MimeTypes.IMAGE_PNG
      lower.endsWith(".webp") -> MimeTypes.IMAGE_WEBP
      else -> {
        val detected = runCatching { context.contentResolver.getType(Uri.parse(uriStr)) }.getOrNull()
        detected?.takeIf { it.startsWith("image/") } ?: MimeTypes.IMAGE_JPEG
      }
    }
  }

  private fun computeTargetResolution(project: TimelineProject): Pair<Int, Int> {
    val shortSide = project.resolution.shortSidePx
    val ratio = project.aspectRatio.ratio
    val (rawW, rawH) = if (ratio <= 1f) {
      shortSide to (shortSide / ratio).toInt()
    } else {
      (shortSide * ratio).toInt() to shortSide
    }
    val evenW = ((rawW / 2) * 2).coerceIn(360, 2160)
    val evenH = ((rawH / 2) * 2).coerceIn(360, 3840)
    return evenW to evenH
  }

  private fun createDynamicOverlayEffect(
    clips: List<TimelineClip>,
    width: Int,
    height: Int,
  ): BitmapOverlay {
    val emptyBitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    var cachedKey = ""
    var cachedBitmap: Bitmap = emptyBitmap
    val staticSettings = StaticOverlaySettings.Builder().build()

    return object : BitmapOverlay() {
      override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1_000L
        val active = clips.filter { ms >= it.timelineStartMs && ms < it.timelineEndMs }
        if (active.isEmpty()) return emptyBitmap
        val key = active.joinToString("|") { it.id }
        if (key == cachedKey) return cachedBitmap

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scaleFactor = width / 360f
        active.forEach { clip ->
          drawOverlayClip(canvas, clip, width, height, scaleFactor)
        }
        cachedKey = key
        cachedBitmap = bmp
        return bmp
      }

      override fun getOverlaySettings(presentationTimeUs: Long) = staticSettings
    }
  }

  private fun drawOverlayClip(
    canvas: Canvas,
    clip: TimelineClip,
    width: Int,
    height: Int,
    scaleFactor: Float,
  ) {
    if (clip.kind == ClipKind.EFFECT) {
      val tint = when (clip.filterPreset) {
        VideoFilterPreset.FLASH_LIGHT -> Color.argb(95, 255, 255, 255)
        VideoFilterPreset.WARM_FILM -> Color.argb(44, 255, 138, 61)
        VideoFilterPreset.COOL_NOIR -> Color.argb(44, 41, 98, 255)
        VideoFilterPreset.CINEMA_GLOW -> Color.argb(38, 255, 213, 79)
        VideoFilterPreset.BW_MONO -> Color.argb(72, 18, 18, 18)
        else -> Color.TRANSPARENT
      }
      if (tint != Color.TRANSPARENT) {
        canvas.drawColor(tint)
      }
      return
    }
    val cx = (0.5f + clip.offsetX) * width
    val cy = (0.5f + clip.offsetY) * height
    if (clip.kind == ClipKind.TEXT && clip.textContent.isNotBlank()) {
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = clip.textColorHex.toInt()
        textSize = clip.textFontSizeSp * scaleFactor * clip.scale * 0.72f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
      val textWidth = textPaint.measureText(clip.textContent)
      val fm = textPaint.fontMetrics
      val baselineY = cy - (fm.ascent + fm.descent) / 2f
      val padH = 12f * scaleFactor
      val padV = 6f * scaleFactor
      if (Color.alpha(clip.textBgHex.toInt()) > 0) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = clip.textBgHex.toInt()
        }
        val rect = RectF(
          cx - textWidth / 2f - padH,
          baselineY + fm.ascent - padV,
          cx + textWidth / 2f + padH,
          baselineY + fm.descent + padV,
        )
        canvas.drawRoundRect(rect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
      }
      canvas.drawText(clip.textContent, cx, baselineY, textPaint)
    } else if (clip.kind == ClipKind.STICKER && clip.stickerKey.isNotBlank()) {
      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 36f * scaleFactor * clip.scale
        textAlign = Paint.Align.CENTER
      }
      val fm = paint.fontMetrics
      val baselineY = cy - (fm.ascent + fm.descent) / 2f
      canvas.drawText(clip.stickerKey, cx, baselineY, paint)
    }
  }

  private fun publishExportedMp4(tempFile: File, fileName: String): Uri? {
    if (!tempFile.exists()) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CutFrame")
        put(MediaStore.Video.Media.IS_PENDING, 1)
      }
      val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: return null
      context.contentResolver.openOutputStream(uri)?.use { out ->
        tempFile.inputStream().use { input -> input.copyTo(out) }
      }
      values.clear()
      values.put(MediaStore.Video.Media.IS_PENDING, 0)
      context.contentResolver.update(uri, values, null, null)
      tempFile.delete()
      return uri
    } else {
      val moviesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "CutFrame").apply {
        mkdirs()
      }
      val destFile = File(moviesDir, fileName)
      tempFile.copyTo(destFile, overwrite = true)
      tempFile.delete()
      return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
    }
  }
}

@OptIn(UnstableApi::class)
private class ConstantSpeedProvider(speed: Float) : SpeedProvider {
  private val clampedSpeed = speed.coerceIn(0.25f, 4.0f)

  override fun getSpeed(timeUs: Long): Float = clampedSpeed

  override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

@OptIn(UnstableApi::class)
private fun createAudioEffects(volume: Float): androidx.media3.transformer.Effects {
  val clamped = volume.coerceIn(0f, 2f)
  if (abs(clamped - 1f) < 0.02f) {
    return androidx.media3.transformer.Effects(emptyList(), emptyList())
  }
  val processor = ChannelMixingAudioProcessor().apply {
    putChannelMixingMatrix(
      ChannelMixingMatrix(2, 2, floatArrayOf(clamped, 0f, 0f, clamped))
    )
    putChannelMixingMatrix(
      ChannelMixingMatrix(1, 1, floatArrayOf(clamped))
    )
  }
  return androidx.media3.transformer.Effects(listOf<AudioProcessor>(processor), emptyList())
}
