package com.example.editor.model

import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object TimelineOperations {

  fun normalizeMainTrack(project: TimelineProject): TimelineProject {
    val mainIdx = project.tracks.indexOfFirst { it.type == TrackType.MAIN_VIDEO }
    if (mainIdx < 0) return project
    val main = project.tracks[mainIdx]
    var cursor = 0L
    val compacted = main.clips.map { clip ->
      val updated = if (clip.timelineStartMs != cursor) clip.copy(timelineStartMs = cursor) else clip
      cursor += updated.effectiveDurationMs
      updated
    }
    val updatedTracks = project.tracks.toMutableList().apply {
      set(mainIdx, main.copy(clips = compacted))
    }
    return project.copy(tracks = updatedTracks)
  }

  fun trimClipLeft(
    project: TimelineProject,
    trackId: String,
    clipId: String,
    deltaTimelineMs: Long,
  ): Pair<TimelineProject, Long>? {
    val trackIdx = project.tracks.indexOfFirst { it.id == trackId }
    if (trackIdx < 0) return null
    val track = project.tracks[trackIdx]
    val clipIdx = track.clips.indexOfFirst { it.id == clipId }
    if (clipIdx < 0) return null
    val clip = track.clips[clipIdx]

    val minDurationMs = project.frameDurationMs.coerceAtLeast(100L)

    val updatedClip = if (track.type == TrackType.MAIN_VIDEO) {
      if (clip.isResizableBeyondSource) {
        val newDuration = (clip.effectiveDurationMs - deltaTimelineMs).coerceIn(minDurationMs, 300_000L)
        clip.copy(trimEndMs = clip.trimStartMs + (newDuration * clip.speed).roundToLong())
      } else {
        val sourceDelta = (deltaTimelineMs * clip.speed).roundToLong()
        val maxTrimStart = clip.trimEndMs - (minDurationMs * clip.speed).roundToLong()
        val newTrimStart = (clip.trimStartMs + sourceDelta).coerceIn(0L, maxTrimStart.coerceAtLeast(0L))
        clip.copy(trimStartMs = newTrimStart)
      }
    } else {
      val anchorEnd = clip.timelineEndMs
      val prevClipEnd = track.clips.getOrNull(clipIdx - 1)?.timelineEndMs ?: 0L
      val desiredStart = (clip.timelineStartMs + deltaTimelineMs).coerceIn(prevClipEnd, (anchorEnd - minDurationMs).coerceAtLeast(prevClipEnd))

      if (clip.isResizableBeyondSource) {
        val newDuration = (anchorEnd - desiredStart).coerceIn(minDurationMs, 300_000L)
        clip.copy(
          timelineStartMs = anchorEnd - newDuration,
          trimEndMs = clip.trimStartMs + (newDuration * clip.speed).roundToLong(),
        )
      } else {
        val actualTimelineShift = desiredStart - clip.timelineStartMs
        val sourceDelta = (actualTimelineShift * clip.speed).roundToLong()
        val maxTrimStart = clip.trimEndMs - (minDurationMs * clip.speed).roundToLong()
        val newTrimStart = (clip.trimStartMs + sourceDelta).coerceIn(0L, maxTrimStart.coerceAtLeast(0L))
        val clampedSourceShift = newTrimStart - clip.trimStartMs
        val clampedTimelineShift = (clampedSourceShift / clip.speed).roundToLong()
        clip.copy(
          timelineStartMs = (clip.timelineStartMs + clampedTimelineShift).coerceAtLeast(prevClipEnd),
          trimStartMs = newTrimStart,
        )
      }
    }

    val updatedClips = track.clips.toMutableList().apply { set(clipIdx, updatedClip) }
    val updatedTracks = project.tracks.toMutableList().apply {
      set(trackIdx, track.copy(clips = updatedClips))
    }
    val normalized = normalizeMainTrack(project.copy(tracks = updatedTracks))
    val normalizedClip = normalized.tracks[trackIdx].clips[clipIdx]
    return normalized to normalizedClip.timelineStartMs
  }

  fun trimClipRight(
    project: TimelineProject,
    trackId: String,
    clipId: String,
    deltaTimelineMs: Long,
  ): Pair<TimelineProject, Long>? {
    val trackIdx = project.tracks.indexOfFirst { it.id == trackId }
    if (trackIdx < 0) return null
    val track = project.tracks[trackIdx]
    val clipIdx = track.clips.indexOfFirst { it.id == clipId }
    if (clipIdx < 0) return null
    val clip = track.clips[clipIdx]

    val minDurationMs = project.frameDurationMs.coerceAtLeast(100L)
    val maxAllowedEndTimeline = if (track.type == TrackType.MAIN_VIDEO) {
      Long.MAX_VALUE
    } else {
      track.clips.getOrNull(clipIdx + 1)?.timelineStartMs ?: Long.MAX_VALUE
    }

    val updatedClip = if (clip.isResizableBeyondSource) {
      val maxSpan = if (maxAllowedEndTimeline == Long.MAX_VALUE) 300_000L else (maxAllowedEndTimeline - clip.timelineStartMs).coerceAtMost(300_000L)
      val newDuration = (clip.effectiveDurationMs + deltaTimelineMs).coerceIn(minDurationMs, maxSpan.coerceAtLeast(minDurationMs))
      clip.copy(trimEndMs = clip.trimStartMs + (newDuration * clip.speed).roundToLong())
    } else {
      val sourceDelta = (deltaTimelineMs * clip.speed).roundToLong()
      val maxSourceEndByNeighbor = if (maxAllowedEndTimeline == Long.MAX_VALUE) {
        clip.sourceDurationMs
      } else {
        val maxDuration = (maxAllowedEndTimeline - clip.timelineStartMs).coerceAtLeast(minDurationMs)
        (clip.trimStartMs + (maxDuration * clip.speed).roundToLong()).coerceAtMost(clip.sourceDurationMs)
      }
      val minSourceEnd = clip.trimStartMs + (minDurationMs * clip.speed).roundToLong()
      val newTrimEnd = (clip.trimEndMs + sourceDelta).coerceIn(minSourceEnd, maxSourceEndByNeighbor.coerceAtLeast(minSourceEnd))
      clip.copy(trimEndMs = newTrimEnd)
    }

    val updatedClips = track.clips.toMutableList().apply { set(clipIdx, updatedClip) }
    val updatedTracks = project.tracks.toMutableList().apply {
      set(trackIdx, track.copy(clips = updatedClips))
    }
    val normalized = normalizeMainTrack(project.copy(tracks = updatedTracks))
    val normalizedClip = normalized.tracks[trackIdx].clips[clipIdx]
    return normalized to (normalizedClip.timelineEndMs - 1L).coerceAtLeast(normalizedClip.timelineStartMs)
  }

  fun slideClip(
    project: TimelineProject,
    trackId: String,
    clipId: String,
    deltaTimelineMs: Long,
    playheadMs: Long,
    snapToFrame: Boolean,
  ): Pair<TimelineProject, Boolean>? {
    val trackIdx = project.tracks.indexOfFirst { it.id == trackId }
    if (trackIdx < 0) return null
    val track = project.tracks[trackIdx]
    val clipIdx = track.clips.indexOfFirst { it.id == clipId }
    if (clipIdx < 0) return null
    val clip = track.clips[clipIdx]

    if (track.type == TrackType.MAIN_VIDEO) {
      val virtualCenter = clip.timelineStartMs + clip.effectiveDurationMs / 2L + deltaTimelineMs
      val prev = track.clips.getOrNull(clipIdx - 1)
      val next = track.clips.getOrNull(clipIdx + 1)
      val mutable = track.clips.toMutableList()
      if (prev != null && virtualCenter < prev.timelineStartMs + prev.effectiveDurationMs / 2L) {
        mutable[clipIdx - 1] = clip
        mutable[clipIdx] = prev
      } else if (next != null && virtualCenter > next.timelineStartMs + next.effectiveDurationMs / 2L) {
        mutable[clipIdx + 1] = clip
        mutable[clipIdx] = next
      } else {
        return null
      }
      val updatedTracks = project.tracks.toMutableList().apply {
        set(trackIdx, track.copy(clips = mutable))
      }
      return normalizeMainTrack(project.copy(tracks = updatedTracks)) to true
    }

    val duration = clip.effectiveDurationMs
    var proposedStart = (clip.timelineStartMs + deltaTimelineMs).coerceAtLeast(0L)
    if (snapToFrame) {
      val snapPoints = buildList {
        add(0L)
        add(playheadMs)
        project.tracks.flatMap { it.clips }.filter { it.id != clipId }.forEach {
          add(it.timelineStartMs)
          add(it.timelineEndMs)
        }
      }
      val closestStart = snapPoints.minByOrNull { abs(it - proposedStart) }
      proposedStart = if (closestStart != null && abs(closestStart - proposedStart) < 70L) {
        closestStart
      } else {
        project.snapMsToFrame(proposedStart)
      }
    }

    val prevEnd = track.clips.getOrNull(clipIdx - 1)?.timelineEndMs ?: 0L
    val nextStart = track.clips.getOrNull(clipIdx + 1)?.timelineStartMs ?: Long.MAX_VALUE
    val maxStart = if (nextStart == Long.MAX_VALUE) Long.MAX_VALUE else (nextStart - duration).coerceAtLeast(prevEnd)
    val clampedStart = proposedStart.coerceIn(prevEnd, maxStart)
    val updatedClip = clip.copy(timelineStartMs = clampedStart)

    val updatedClips = track.clips.toMutableList().apply { set(clipIdx, updatedClip) }
    val updatedTracks = project.tracks.toMutableList().apply {
      set(trackIdx, track.copy(clips = updatedClips))
    }
    return project.copy(tracks = updatedTracks) to false
  }

  fun splitClipAt(
    project: TimelineProject,
    trackId: String?,
    clipId: String?,
    playheadMs: Long,
  ): Pair<TimelineProject, EditorSelection>? {
    val targetPair: Pair<Int, Int>? = if (trackId != null && clipId != null) {
      val tIdx = project.tracks.indexOfFirst { it.id == trackId }
      val cIdx = if (tIdx >= 0) project.tracks[tIdx].clips.indexOfFirst { it.id == clipId } else -1
      if (tIdx >= 0 && cIdx >= 0) tIdx to cIdx else null
    } else {
      val mainIdx = project.tracks.indexOfFirst { it.type == TrackType.MAIN_VIDEO }
      val cIdx = if (mainIdx >= 0) {
        project.tracks[mainIdx].clips.indexOfFirst {
          playheadMs > it.timelineStartMs + 100L && playheadMs < it.timelineEndMs - 100L
        }
      } else -1
      if (mainIdx >= 0 && cIdx >= 0) mainIdx to cIdx else null
    }

    val (trackIdx, clipIdx) = targetPair ?: return null
    val track = project.tracks[trackIdx]
    val clip = track.clips[clipIdx]
    if (playheadMs <= clip.timelineStartMs + 100L || playheadMs >= clip.timelineEndMs - 100L) return null

    val splitOffsetTimeline = playheadMs - clip.timelineStartMs
    val splitOffsetSource = (splitOffsetTimeline * clip.speed).roundToLong()
    val splitSourceMs = (clip.trimStartMs + splitOffsetSource).coerceIn(clip.trimStartMs + 50L, clip.trimEndMs - 50L)

    val firstHalf = clip.copy(trimEndMs = splitSourceMs)
    val secondHalf = clip.copy(
      id = UUID.randomUUID().toString(),
      timelineStartMs = playheadMs,
      trimStartMs = splitSourceMs,
      transitionIn = TransitionType.NONE,
    )

    val updatedClips = track.clips.toMutableList().apply {
      set(clipIdx, firstHalf)
      add(clipIdx + 1, secondHalf)
    }
    val updatedTracks = project.tracks.toMutableList().apply {
      set(trackIdx, track.copy(clips = updatedClips))
    }
    val normalized = normalizeMainTrack(project.copy(tracks = updatedTracks))
    return normalized to EditorSelection(track.id, secondHalf.id)
  }
}
