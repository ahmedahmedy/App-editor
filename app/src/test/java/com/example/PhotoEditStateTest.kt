package com.example

import com.example.photo.BgReplaceMode
import com.example.photo.PhotoEditState
import com.example.photo.PhotoEditorTab
import com.example.photo.PhotoFilterPreset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditStateTest {

  @Test
  fun defaultState_doesNotNeedMaskOrColorMatrix() {
    val state = PhotoEditState()
    assertFalse(state.needsSegmentationMask)
    assertFalse(state.isTransparentCutout)
    assertFalse(state.hasAnyColorAdjustments)
  }

  @Test
  fun activeModes_enableExpectedPipelines() {
    val blurState = PhotoEditState(bgBlurEnabled = true)
    assertTrue(blurState.needsSegmentationMask)

    val cutoutState = PhotoEditState(bgEnhancerEnabled = true, bgMode = BgReplaceMode.TRANSPARENT)
    assertTrue(cutoutState.needsSegmentationMask)
    assertTrue(cutoutState.isTransparentCutout)

    val colorState = PhotoEditState(colorsEnabled = true, filterPreset = PhotoFilterPreset.VIVID)
    assertTrue(colorState.hasAnyColorAdjustments)

    assertTrue(PhotoEditorTab.entries.any { it == PhotoEditorTab.BG_BLUR })
    assertTrue(PhotoEditorTab.entries.any { it == PhotoEditorTab.BG_ENHANCER })
    assertTrue(PhotoEditorTab.entries.any { it == PhotoEditorTab.FACE_RETOUCH })
    assertTrue(PhotoEditorTab.entries.any { it == PhotoEditorTab.ENHANCE })
  }
}
