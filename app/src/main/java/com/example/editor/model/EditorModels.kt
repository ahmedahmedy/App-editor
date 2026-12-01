package com.example.editor.model

import java.util.UUID
import kotlin.math.roundToLong

enum class AspectRatioOption(
  val label: String,
  val ratio: Float,
  val widthWeight: Int,
  val heightWeight: Int,
) {
  RATIO_9_16("9:16", 9f / 16f, 9, 16),
  RATIO_16_9("16:9", 16f / 9f, 16, 9),
  RATIO_1_1("1:1", 1f, 1, 1),
  RATIO_4_5("4:5", 4f / 5f, 4, 5),
  RATIO_4_3("4:3", 4f / 3f, 4, 3),
}

enum class ExportResolution(val label: String, val shortSidePx: Int) {
  RES_720P("720P", 720),
  RES_1080P("1080P", 1080),
  RES_4K("4K", 2160),
}

enum class TrackType {
  MAIN_VIDEO,
  OVERLAY_VIDEO,
  AUDIO,
  TEXT,
  STICKER,
  EFFECT,
}

enum class ClipKind {
  VIDEO,
  IMAGE,
  AUDIO,
  TEXT,
  STICKER,
  EFFECT,
}

enum class VideoFilterPreset(val displayName: String) {
  NONE("Original"),
  VIVID("Vivid"),
  WARM_FILM("Warm Film"),
  COOL_NOIR("Cool Noir"),
  BW_MONO("B&W Mono"),
  FLASH_LIGHT("Flash Light"),
  CINEMA_GLOW("Cinema Glow"),
  VHS_RETRO("Retro Tape"),
}

enum class TransitionType(val displayName: String) {
  NONE("Cut"),
  DISSOLVE("Dissolve"),
  ZOOM_IN("Zoom"),
  FLASH("Flash"),
}

enum class ToolCategory(val label: String) {
  EDIT("Edit"),
  RATIO("Ratio"),
  OVERLAY("Overlay"),
  EFFECT("Effect"),
  AUDIO("Audio"),
  SUBTITLE("Subtitle"),
  STICKER("Sticker"),
}

data class TimelineClip(
  val id: String = UUID.randomUUID().toString(),
  val kind: ClipKind,
  val label: String,
  val mediaUri: String? = null,
  val sourceDurationMs: Long = 5_000L,
  val timelineStartMs: Long = 0L,
  val trimStartMs: Long = 0L,
  val trimEndMs: Long = 5_000L,
  val speed: Float = 1.0f,
  val volume: Float = 1.0f,
  val isMuted: Boolean = false,
  val rotationDegrees: Float = 0f,
  val flipHorizontal: Boolean = false,
  val opacity: Float = 1.0f,
  val scale: Float = 1.0f,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val filterPreset: VideoFilterPreset = VideoFilterPreset.NONE,
  val textContent: String = "",
  val textColorHex: Long = 0xFFFFFFFF,
  val textBgHex: Long = 0x99090A0F,
  val textFontSizeSp: Float = 24f,
  val stickerKey: String = "",
  val fadeInMs: Long = 0L,
  val fadeOutMs: Long = 0L,
  val transitionIn: TransitionType = TransitionType.NONE,
  val sourceHasAudio: Boolean = true,
) {
  val sourceSpanMs: Long
    get() = (trimEndMs - trimStartMs).coerceAtLeast(100L)

  val effectiveDurationMs: Long
    get() = (sourceSpanMs / speed.coerceIn(0.25f, 4.0f)).roundToLong().coerceAtLeast(100L)

  val timelineEndMs: Long
    get() = timelineStartMs + effectiveDurationMs

  val isResizableBeyondSource: Boolean
    get() = kind == ClipKind.IMAGE || kind == ClipKind.TEXT || kind == ClipKind.STICKER || kind == ClipKind.EFFECT
}

data class TimelineTrack(
  val id: String = UUID.randomUUID().toString(),
  val type: TrackType,
  val name: String,
  val isMuted: Boolean = false,
  val isLocked: Boolean = false,
  val isVisible: Boolean = true,
  val clips: List<TimelineClip> = emptyList(),
)

data class TimelineProject(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "Untitled Project",
  val createdAtMs: Long = System.currentTimeMillis(),
  val updatedAtMs: Long = System.currentTimeMillis(),
  val isPhotoProject: Boolean = false,
  val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_9_16,
  val resolution: ExportResolution = ExportResolution.RES_1080P,
  val fps: Int = 30,
  val coverTimestampMs: Long = 0L,
  val coverUri: String? = null,
  val tracks: List<TimelineTrack> = listOf(
    TimelineTrack(
      id = "main_video_track",
      type = TrackType.MAIN_VIDEO,
      name = "Main",
      clips = emptyList(),
    )
  ),
) {
  val totalDurationMs: Long
    get() = tracks.flatMap { it.clips }.maxOfOrNull { it.timelineEndMs } ?: 0L

  val frameDurationMs: Long
    get() = (1000.0 / fps.coerceIn(24, 60)).roundToLong().coerceAtLeast(16L)

  val mainTrack: TimelineTrack?
    get() = tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO }

  val hasAnyMedia: Boolean
    get() = tracks.any { it.clips.isNotEmpty() }
}

data class EditorSelection(
  val trackId: String,
  val clipId: String,
)

sealed interface ExportState {
  data object Idle : ExportState
  data class Exporting(val progressPercent: Int) : ExportState
  data class Completed(val outputUri: String, val fileName: String) : ExportState
  data class Failed(val message: String) : ExportState
}

fun TimelineProject.snapMsToFrame(ms: Long): Long {
  val exactFrameMs = 1000.0 / fps.coerceIn(24, 60)
  val frameIndex = (ms.toDouble() / exactFrameMs).roundToLong().coerceAtLeast(0L)
  return (frameIndex * exactFrameMs).roundToLong()
}

fun formatTimecode(ms: Long): String {
  val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return "%02d:%02d".format(minutes, seconds)
}

fun formatPreciseTimecode(ms: Long, fps: Int = 30): String {
  val clamped = ms.coerceAtLeast(0L)
  val totalSeconds = clamped / 1000L
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  val remainderMs = clamped % 1000L
  val frame = ((remainderMs * fps) / 1000L).coerceIn(0L, (fps - 1).toLong())
  return "%02d:%02d.%02df".format(minutes, seconds, frame)
}
