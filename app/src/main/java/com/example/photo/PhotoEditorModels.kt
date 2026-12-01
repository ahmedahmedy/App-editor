package com.example.photo

enum class PhotoEditorTab(val label: String) {
  RETOUCH("Retouch"),
  FILTERS("Filters"),
  AI_BG("AI Bg"),
  TRANSFORM("Transform"),
  TEXT("Text"),
}

enum class PhotoFilterPreset(val displayName: String) {
  ORIGINAL("Original"),
  VIVID("Vivid"),
  WARM("Warm Glow"),
  COOL("Cool Frost"),
  BW_NOIR("B&W Noir"),
  CINEMA("Cinema"),
  FADE("Film Fade"),
  GOLDEN("Golden Hour"),
}

enum class BgReplaceMode(val displayName: String) {
  KEEP_ORIGINAL("Original"),
  TRANSPARENT("Transparent"),
  BLUR_BG("Blur Bg"),
  SOLID_WHITE("Studio White"),
  SOLID_DARK("Obsidian"),
  GRADIENT_SUNSET("Sunset"),
  GRADIENT_OCEAN("Ocean"),
}

data class PhotoEditState(
  val brightness: Float = 0f,     // -0.4f .. 0.4f
  val contrast: Float = 1.0f,     // 0.6f .. 1.6f
  val saturation: Float = 1.0f,   // 0.0f .. 1.8f
  val warmth: Float = 0f,         // -0.35f .. 0.35f
  val softGlow: Float = 0f,       // 0.0f .. 1.0f (retouch skin/softness)
  val vignette: Float = 0f,       // 0.0f .. 1.0f
  val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
  val bgRemoved: Boolean = false,
  val bgMode: BgReplaceMode = BgReplaceMode.KEEP_ORIGINAL,
  val rotationDegrees: Float = 0f,
  val flipHorizontal: Boolean = false,
  val overlayText: String = "",
  val textColorHex: Long = 0xFFFFFFFFL,
  val textBgHex: Long = 0x88090A0FL,
  val textPositionY: Float = 0.82f, // 0.15f .. 0.9f
)

sealed interface PhotoSaveState {
  data object Idle : PhotoSaveState
  data object Saving : PhotoSaveState
  data class Saved(val uriString: String, val fileName: String) : PhotoSaveState
  data class Error(val message: String) : PhotoSaveState
}
