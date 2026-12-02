package com.example.editor.model

import java.util.UUID
import kotlin.math.abs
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

enum class FxStyle(val displayName: String) {
  NONE("None"),
  FLASH("Flash"),
  RETRO_VHS("Retro VHS"),
  CINEMA_GLOW("Cinema Glow"),
  NEON_EDGE("Neon Edge"),
  DREAM_HAZE("Dream Haze"),
  PRISM_SHIFT("Prism Shift"),
  FILM_GRAIN("Film Grain"),
}

enum class ClipAnimationType(val displayName: String) {
  NONE("None"),
  FADE("Fade"),
  SLIDE_UP("Slide Up"),
  SLIDE_DOWN("Slide Down"),
  SLIDE_LEFT("Slide Left"),
  SLIDE_RIGHT("Slide Right"),
  ZOOM_IN("Zoom In"),
  ZOOM_OUT("Zoom Out"),
  PULSE("Pulse"),
  BOUNCE("Bounce"),
  SHAKE("Shake"),
  SPIN("Spin"),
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

enum class ToolbarSection(val label: String) {
  BASIC("Basic"),
  FILTERS_FX("Filters & FX"),
  GRAPHICS("Text & GFX"),
  AUDIO("Audio"),
}

enum class EditorTool(val label: String, val section: ToolbarSection) {
  // Basic Editing
  SPLIT("Split", ToolbarSection.BASIC),
  DELETE("Delete", ToolbarSection.BASIC),
  COPY("Copy", ToolbarSection.BASIC),
  TRIM("Trim", ToolbarSection.BASIC),
  CROP("Crop", ToolbarSection.BASIC),
  ROTATE("Rotate", ToolbarSection.BASIC),
  FLIP("Flip", ToolbarSection.BASIC),
  REPLACE("Replace", ToolbarSection.BASIC),
  REVERSE("Reverse", ToolbarSection.BASIC),
  FREEZE("Freeze", ToolbarSection.BASIC),
  SPEED("Speed", ToolbarSection.BASIC),
  VOLUME("Volume", ToolbarSection.BASIC),
  RATIO("Ratio", ToolbarSection.BASIC),

  // Filters & Effects
  FILTERS("Filters", ToolbarSection.FILTERS_FX),
  ADJUST("Adjust", ToolbarSection.FILTERS_FX),
  FX("FX", ToolbarSection.FILTERS_FX),
  BLUR("Blur", ToolbarSection.FILTERS_FX),
  GLITCH("Glitch", ToolbarSection.FILTERS_FX),
  VIGNETTE("Vignette", ToolbarSection.FILTERS_FX),
  SHARPEN("Sharpen", ToolbarSection.FILTERS_FX),

  // Text & Graphics
  TEXT("Text", ToolbarSection.GRAPHICS),
  STICKERS("Stickers", ToolbarSection.GRAPHICS),
  OVERLAY("Overlay", ToolbarSection.GRAPHICS),
  ANIMATION("Animation", ToolbarSection.GRAPHICS),
  CHROMA_KEY("Chroma Key", ToolbarSection.GRAPHICS),

  // Audio Editing
  MUSIC("Music", ToolbarSection.AUDIO),
  SOUND_FX("Sound FX", ToolbarSection.AUDIO),
  VOICEOVER("Voiceover", ToolbarSection.AUDIO),
  EXTRACT_AUDIO("Extract", ToolbarSection.AUDIO),
  FADE("Fade", ToolbarSection.AUDIO),
  AUDIO_SYNC("Sync", ToolbarSection.AUDIO),
}

data class TimelineClip(
  val id: String = UUID.randomUUID().toString(),
  val kind: ClipKind,
  val label: String,
  val mediaUri: String? = null,
  val originalMediaUri: String? = null,
  val isReversed: Boolean = false,
  val sourceDurationMs: Long = 5_000L,
  val timelineStartMs: Long = 0L,
  val trimStartMs: Long = 0L,
  val trimEndMs: Long = 5_000L,
  val speed: Float = 1.0f,
  val volume: Float = 1.0f,
  val isMuted: Boolean = false,
  val rotationDegrees: Float = 0f,
  val flipHorizontal: Boolean = false,
  val flipVertical: Boolean = false,
  val cropLeft: Float = 0f,
  val cropTop: Float = 0f,
  val cropRight: Float = 1f,
  val cropBottom: Float = 1f,
  val opacity: Float = 1.0f,
  val scale: Float = 1.0f,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val filterPreset: VideoFilterPreset = VideoFilterPreset.NONE,
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val saturation: Float = 0f,
  val exposure: Float = 0f,
  val temperature: Float = 0f,
  val highlights: Float = 0f,
  val shadows: Float = 0f,
  val blurAmount: Float = 0f,
  val glitchAmount: Float = 0f,
  val vignetteAmount: Float = 0f,
  val sharpenAmount: Float = 0f,
  val fxStyle: FxStyle = FxStyle.NONE,
  val fxIntensity: Float = 0.7f,
  val animIn: ClipAnimationType = ClipAnimationType.NONE,
  val animInDurationMs: Long = 500L,
  val animOut: ClipAnimationType = ClipAnimationType.NONE,
  val animOutDurationMs: Long = 500L,
  val animCombo: ClipAnimationType = ClipAnimationType.NONE,
  val chromaKeyEnabled: Boolean = false,
  val chromaKeyColorHex: Long = 0xFF00CC44,
  val chromaKeySensitivity: Float = 0.28f,
  val chromaKeySmoothness: Float = 0.12f,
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

  val hasCrop: Boolean
    get() = cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f

  val hasColorAdjustments: Boolean
    get() = abs(brightness) > 0.01f ||
      abs(contrast) > 0.01f ||
      abs(saturation) > 0.01f ||
      abs(exposure) > 0.01f ||
      abs(temperature) > 0.01f ||
      abs(highlights) > 0.01f ||
      abs(shadows) > 0.01f

  val hasVisualEnhancements: Boolean
    get() = hasColorAdjustments ||
      blurAmount > 0.02f ||
      glitchAmount > 0.02f ||
      vignetteAmount > 0.02f ||
      sharpenAmount > 0.02f ||
      fxStyle != FxStyle.NONE ||
      chromaKeyEnabled

  val hasAnimations: Boolean
    get() = animIn != ClipAnimationType.NONE ||
      animOut != ClipAnimationType.NONE ||
      animCombo != ClipAnimationType.NONE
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
