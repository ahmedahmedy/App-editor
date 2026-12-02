package com.example

import com.example.editor.model.ClipKind
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineOperations
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineOperationsTest {

  private fun sampleVideoProject(): TimelineProject {
    val clip1 = TimelineClip(
      id = "v1",
      kind = ClipKind.VIDEO,
      label = "Scene1",
      mediaUri = "file:///scene1.mp4",
      sourceDurationMs = 10_000L,
      timelineStartMs = 0L,
      trimStartMs = 2_000L,
      trimEndMs = 7_000L,
    )
    val clip2 = TimelineClip(
      id = "v2",
      kind = ClipKind.VIDEO,
      label = "Scene2",
      mediaUri = "file:///scene2.mp4",
      sourceDurationMs = 8_000L,
      timelineStartMs = 5_000L,
      trimStartMs = 0L,
      trimEndMs = 4_000L,
    )
    val audio1 = TimelineClip(
      id = "a1",
      kind = ClipKind.AUDIO,
      label = "Beat",
      mediaUri = "file:///beat.m4a",
      sourceDurationMs = 15_000L,
      timelineStartMs = 1_000L,
      trimStartMs = 1_000L,
      trimEndMs = 6_000L,
    )
    return TimelineProject(
      id = "p1",
      fps = 30,
      tracks = listOf(
        TimelineTrack(id = "main", type = TrackType.MAIN_VIDEO, name = "Main", clips = listOf(clip1, clip2)),
        TimelineTrack(id = "audio1", type = TrackType.AUDIO, name = "Audio 1", clips = listOf(audio1)),
      ),
    )
  }

  @Test
  fun trimLeft_expandsAndContractsFrameByFrame() {
    val project = sampleVideoProject()
    val frameMs = project.frameDurationMs // 33ms

    // Contract v1 from the left by 3 frames (+99ms)
    val contracted = TimelineOperations.trimClipLeft(project, "main", "v1", frameMs * 3)
    assertNotNull(contracted)
    val (p1, _) = contracted!!
    val v1Contracted = p1.tracks[0].clips[0]
    val v2ShiftedLeft = p1.tracks[0].clips[1]
    assertEquals(2_000L + frameMs * 3, v1Contracted.trimStartMs)
    assertEquals(5_000L - frameMs * 3, v1Contracted.effectiveDurationMs)
    assertEquals(v1Contracted.effectiveDurationMs, v2ShiftedLeft.timelineStartMs)

    // Expand v1 back to the left by 6 frames (-198ms, recovering earlier source frames)
    val expanded = TimelineOperations.trimClipLeft(p1, "main", "v1", -(frameMs * 6))
    assertNotNull(expanded)
    val (p2, _) = expanded!!
    val v1Expanded = p2.tracks[0].clips[0]
    assertEquals(2_000L - frameMs * 3, v1Expanded.trimStartMs)
    assertEquals(5_000L + frameMs * 3, v1Expanded.effectiveDurationMs)
  }

  @Test
  fun trimRight_audioTrack_expandsAndContractsWithoutShiftingStart() {
    val project = sampleVideoProject()
    val expanded = TimelineOperations.trimClipRight(project, "audio1", "a1", 1_500L)
    assertNotNull(expanded)
    val (p1, _) = expanded!!
    val a1 = p1.tracks[1].clips[0]
    assertEquals(1_000L, a1.timelineStartMs)
    assertEquals(6_500L, a1.effectiveDurationMs)

    val contracted = TimelineOperations.trimClipRight(p1, "audio1", "a1", -2_000L)
    assertNotNull(contracted)
    val (p2, _) = contracted!!
    assertEquals(4_500L, p2.tracks[1].clips[0].effectiveDurationMs)
  }

  @Test
  fun slideClip_audioTrack_movesSmoothlyAlongTimeline() {
    val project = sampleVideoProject()
    val moved = TimelineOperations.slideClip(
      project = project,
      trackId = "audio1",
      clipId = "a1",
      deltaTimelineMs = 2_000L,
      playheadMs = 0L,
      snapToFrame = true,
    )
    assertNotNull(moved)
    val (p1, _) = moved!!
    assertEquals(3_000L, p1.tracks[1].clips[0].timelineStartMs)
  }

  @Test
  fun splitClipAt_dividesClipSeamlesslyAtPlayhead() {
    val project = sampleVideoProject()
    val split = TimelineOperations.splitClipAt(project, "main", "v1", 2_500L)
    assertNotNull(split)
    val (p1, sel) = split!!
    val mainClips = p1.tracks[0].clips
    assertEquals(3, mainClips.size)
    assertEquals(2_500L, mainClips[0].effectiveDurationMs)
    assertEquals(2_500L, mainClips[1].effectiveDurationMs)
    assertEquals(mainClips[1].id, sel.clipId)
    assertTrue(mainClips[0].trimEndMs == mainClips[1].trimStartMs)
  }

  @Test
  fun clipAnimationEvaluator_computesInOutAndComboTransforms() {
    val clip = TimelineClip(
      kind = ClipKind.VIDEO,
      label = "Animated",
      timelineStartMs = 0L,
      trimStartMs = 0L,
      trimEndMs = 4_000L,
      animIn = com.example.editor.model.ClipAnimationType.FADE,
      animInDurationMs = 1_000L,
      animOut = com.example.editor.model.ClipAnimationType.ZOOM_OUT,
      animOutDurationMs = 1_000L,
      animCombo = com.example.editor.model.ClipAnimationType.PULSE,
    )
    val startEval = com.example.editor.media.ClipAnimationEvaluator.evaluateAtClipTime(clip, clipElapsedMs = 0L)
    assertEquals(0f, startEval.alpha, 0.01f)

    val midEval = com.example.editor.media.ClipAnimationEvaluator.evaluateAtClipTime(clip, clipElapsedMs = 2_000L)
    assertEquals(1f, midEval.alpha, 0.01f)

    val endEval = com.example.editor.media.ClipAnimationEvaluator.evaluateAtClipTime(clip, clipElapsedMs = 3_950L)
    assertTrue(endEval.scaleX < 0.7f)
  }

  @Test
  fun timelineClip_visualEnhancementFlagsAndAllToolbarSectionsCovered() {
    val base = TimelineClip(kind = ClipKind.VIDEO, label = "Plain")
    assertTrue(!base.hasCrop)
    assertTrue(!base.hasColorAdjustments)
    assertTrue(!base.hasVisualEnhancements)
    assertTrue(!base.hasAnimations)

    val edited = base.copy(
      cropLeft = 0.1f,
      exposure = 0.25f,
      glitchAmount = 0.4f,
      animIn = com.example.editor.model.ClipAnimationType.SLIDE_UP,
    )
    assertTrue(edited.hasCrop)
    assertTrue(edited.hasColorAdjustments)
    assertTrue(edited.hasVisualEnhancements)
    assertTrue(edited.hasAnimations)

    val sections = com.example.editor.model.EditorTool.entries.map { it.section }.toSet()
    assertEquals(com.example.editor.model.ToolbarSection.entries.toSet(), sections)
    assertEquals(31, com.example.editor.model.EditorTool.entries.size)
  }

  @Test
  fun photoAndAudioClip_splitAndTrimBehavior() {
    val photo = TimelineClip(
      id = "img1",
      kind = ClipKind.IMAGE,
      label = "CoverPhoto",
      mediaUri = "file:///photo.jpg",
      sourceDurationMs = 300_000L,
      timelineStartMs = 0L,
      trimStartMs = 0L,
      trimEndMs = 5_000L,
    )
    val audio = TimelineClip(
      id = "song1",
      kind = ClipKind.AUDIO,
      label = "ThemeSong",
      mediaUri = "file:///song.mp3",
      sourceDurationMs = 12_000L,
      timelineStartMs = 0L,
      trimStartMs = 0L,
      trimEndMs = 6_000L,
    )
    val project = TimelineProject(
      id = "p_img_aud",
      fps = 30,
      tracks = listOf(
        TimelineTrack(id = "overlay1", type = TrackType.OVERLAY_VIDEO, name = "Overlay 1", clips = listOf(photo)),
        TimelineTrack(id = "audio1", type = TrackType.AUDIO, name = "Audio 1", clips = listOf(audio)),
      ),
    )

    // Split overlay photo at 2.0s
    val splitPhoto = TimelineOperations.splitClipAt(project, "overlay1", "img1", 2_000L)
    assertNotNull(splitPhoto)
    val (pAfterPhotoSplit, photoSel) = splitPhoto!!
    assertEquals(2, pAfterPhotoSplit.tracks[0].clips.size)
    assertEquals(2_000L, pAfterPhotoSplit.tracks[0].clips[0].effectiveDurationMs)
    assertEquals(3_000L, pAfterPhotoSplit.tracks[0].clips[1].effectiveDurationMs)
    assertEquals(pAfterPhotoSplit.tracks[0].clips[1].id, photoSel.clipId)

    // Split audio song at 3.0s
    val splitAudio = TimelineOperations.splitClipAt(pAfterPhotoSplit, "audio1", "song1", 3_000L)
    assertNotNull(splitAudio)
    val (pAfterAudioSplit, audioSel) = splitAudio!!
    assertEquals(2, pAfterAudioSplit.tracks[1].clips.size)
    assertEquals(3_000L, pAfterAudioSplit.tracks[1].clips[0].effectiveDurationMs)
    assertEquals(3_000L, pAfterAudioSplit.tracks[1].clips[1].effectiveDurationMs)
    assertEquals(pAfterAudioSplit.tracks[1].clips[1].id, audioSel.clipId)
  }

  @Test
  fun filterCategoriesAndIntensity_areConsistent() {
    val clip = TimelineClip(kind = ClipKind.VIDEO, label = "Sample")
    assertEquals(1.0f, clip.filterIntensity, 0.001f)
    val aesthetic = com.example.editor.model.VideoFilterPreset.entries.filter {
      it.category == com.example.editor.model.FilterCategory.AESTHETIC
    }
    assertTrue(aesthetic.size >= 5)
    val grade = com.example.editor.model.VideoFilterPreset.A1.gradeSpec()
    assertTrue(grade.rScale > 1f)
  }
}
