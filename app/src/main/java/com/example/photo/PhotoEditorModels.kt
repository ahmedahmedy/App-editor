package com.example.photo

enum class PhotoEditorTab(val label: String) {
  BG_BLUR("Background\nBlur"),
  COLORS("Colors"),
  BG_ENHANCER("Background\nEnhancer"),
  FACE_RETOUCH("Face\nRetouch"),
  ENHANCE("Enhance"),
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
  TRANSPARENT("Cutout"),
  SOLID_WHITE("White"),
  SOLID_DARK("Obsidian"),
  GRADIENT_SUNSET("Sunset"),
  GRADIENT_OCEAN("Ocean"),
}

data class PhotoEditState(
  // 1. Background Blur
  val bgBlurEnabled: Boolean = false,
  val bgBlurStrength: Float = 0.65f,     // 0.0f .. 1.0f

  // 2. Colors
  val colorsEnabled: Boolean = false,
  val brightness: Float = 0f,            // -0.4f .. 0.4f
  val contrast: Float = 1.0f,            // 0.6f .. 1.6f
  val saturation: Float = 1.0f,          // 0.0f .. 1.8f
  val warmth: Float = 0f,                // -0.35f .. 0.35f
  val vignette: Float = 0f,              // 0.0f .. 1.0f
  val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,

  // 3. Background Enhancer
  val bgEnhancerEnabled: Boolean = false,
  val bgEnhanceBoost: Float = 0.55f,     // 0.0f .. 1.0f
  val bgMode: BgReplaceMode = BgReplaceMode.KEEP_ORIGINAL,

  // 4. Face Retouch
  val faceRetouchEnabled: Boolean = false,
  val skinSmooth: Float = 0.55f,         // 0.0f .. 1.0f
  val faceBrighten: Float = 0.25f,       // 0.0f .. 1.0f

  // 5. Auto Enhance (Sharpen + Clarity + Tone)
  val enhanceEnabled: Boolean = false,
  val enhanceStrength: Float = 0.60f,    // 0.0f .. 1.0f

  // 6. Transform & Text
  val rotationDegrees: Float = 0f,
  val flipHorizontal: Boolean = false,
  val overlayText: String = "",
  val textColorHex: Long = 0xFFFFFFFFL,
  val textBgHex: Long = 0x88090A0FL,
  val textPositionY: Float = 0.82f,
) {
  val needsSegmentationMask: Boolean
    get() = bgBlurEnabled || bgEnhancerEnabled || faceRetouchEnabled

  val isTransparentCutout: Boolean
    get() = bgEnhancerEnabled && bgMode == BgReplaceMode.TRANSPARENT

  val hasAnyColorAdjustments: Boolean
    get() = colorsEnabled && (
      filterPreset != PhotoFilterPreset.ORIGINAL ||
        kotlin.math.abs(brightness) > 0.01f ||
        kotlin.math.abs(contrast - 1f) > 0.01f ||
        kotlin.math.abs(saturation - 1f) > 0.01f ||
        kotlin.math.abs(warmth) > 0.01f ||
        vignette > 0.01f
      )
}

sealed interface PhotoSaveState {
  data object Idle : PhotoSaveState
  data object Saving : PhotoSaveState
  data class Saved(val uriString: String, val fileName: String) : PhotoSaveState
  data class Error(val message: String) : PhotoSaveState
}
