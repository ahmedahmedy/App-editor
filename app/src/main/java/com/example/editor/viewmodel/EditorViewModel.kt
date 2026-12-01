package com.example.editor.viewmodel

import android.app.Application
import android.net.Uri
import android.view.TextureView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.data.AppDatabase
import com.example.editor.data.ProjectRepository
import com.example.editor.data.StudioSettingsStore
import com.example.editor.media.MediaAssetExtractor
import com.example.editor.media.PlaybackEngine
import com.example.editor.media.VideoExportManager
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorSelection
import com.example.editor.model.ExportResolution
import com.example.editor.model.ExportState
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.ToolCategory
import com.example.editor.model.TrackType
import com.example.editor.model.TransitionType
import com.example.editor.model.VideoFilterPreset
import com.example.editor.model.snapMsToFrame
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

class EditorViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = ProjectRepository(
    context = application,
    projectDao = AppDatabase.getInstance(application).projectDao(),
  )
  val assetExtractor = MediaAssetExtractor(application)
  val playbackEngine = PlaybackEngine(application, viewModelScope)
  val exportManager = VideoExportManager(application)

  private val _project = MutableStateFlow(TimelineProject())
  val project: StateFlow<TimelineProject> = _project.asStateFlow()

  val playheadMs: StateFlow<Long> = playbackEngine.playheadMs
  val isPlaying: StateFlow<Boolean> = playbackEngine.isPlaying
  val activeMainImageClip: StateFlow<TimelineClip?> = playbackEngine.activeMainImageClip
  val activeOverlayImageClip: StateFlow<TimelineClip?> = playbackEngine.activeOverlayImageClip
  val activeOverlayVideoClip: StateFlow<TimelineClip?> = playbackEngine.activeOverlayVideoClip
  val activeMainVideoClip: StateFlow<TimelineClip?> = playbackEngine.activeMainVideoClip
  val playbackError: StateFlow<String?> = playbackEngine.playbackError
  val exportState: StateFlow<ExportState> = exportManager.exportState

  private val _selection = MutableStateFlow<EditorSelection?>(null)
  val selection: StateFlow<EditorSelection?> = _selection.asStateFlow()

  private val _timelinePxPerSec = MutableStateFlow(84f)
  val timelinePxPerSec: StateFlow<Float> = _timelinePxPerSec.asStateFlow()

  private val _snapToFrame = MutableStateFlow(StudioSettingsStore(application).load().snapToFrameByDefault)
  val snapToFrame: StateFlow<Boolean> = _snapToFrame.asStateFlow()

  private val _isFullscreen = MutableStateFlow(false)
  val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

  private val _activeTool = MutableStateFlow(ToolCategory.EDIT)
  val activeTool: StateFlow<ToolCategory> = _activeTool.asStateFlow()

  private val _isImporting = MutableStateFlow(false)
  val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

  private val undoStack = ArrayDeque<TimelineProject>()
  private val redoStack = ArrayDeque<TimelineProject>()

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private var gestureSnapshot: TimelineProject? = null
  private var autoSaveJob: Job? = null

  fun loadProject(projectId: String) {
    viewModelScope.launch {
      val loaded = repository.getProject(projectId) ?: repository.createBlankProject()
      undoStack.clear()
      redoStack.clear()
      updateUndoFlags()
      _project.value = loaded
      _selection.value = null
      playbackEngine.clearError()
      playbackEngine.updateProject(loaded, forceReloadMedia = true)
      playbackEngine.seekTo(0L)
    }
  }

  fun attachMainTexture(textureView: TextureView) = playbackEngine.attachMainTexture(textureView)
  fun detachMainTexture(textureView: TextureView) = playbackEngine.detachMainTexture(textureView)
  fun attachOverlayTexture(textureView: TextureView) = playbackEngine.attachOverlayTexture(textureView)
  fun detachOverlayTexture(textureView: TextureView) = playbackEngine.detachOverlayTexture(textureView)
  fun clearPlaybackError() = playbackEngine.clearError()

  fun setTimelineZoom(newPxPerSec: Float) {
    _timelinePxPerSec.value = newPxPerSec.coerceIn(28f, 480f)
  }

  fun zoomTimelineBy(factor: Float) {
    setTimelineZoom(_timelinePxPerSec.value * factor)
  }

  fun toggleSnapToFrame() {
    _snapToFrame.value = !_snapToFrame.value
  }

  fun toggleFullscreen() {
    _isFullscreen.value = !_isFullscreen.value
  }

  fun setActiveTool(category: ToolCategory) {
    _activeTool.value = category
  }

  fun selectClip(trackId: String, clipId: String) {
    _selection.value = EditorSelection(trackId, clipId)
  }

  fun clearSelection() {
    _selection.value = null
  }

  fun selectMainClipAtPlayhead(): Boolean {
    val mainTrack = _project.value.mainTrack ?: return false
    val currentMs = playheadMs.value
    val target = mainTrack.clips.firstOrNull {
      currentMs >= it.timelineStartMs && currentMs < it.timelineEndMs
    } ?: mainTrack.clips.firstOrNull() ?: return false
    _selection.value = EditorSelection(mainTrack.id, target.id)
    return true
  }

  fun selectedClip(): TimelineClip? {
    val sel = _selection.value ?: return null
    return _project.value.tracks
      .firstOrNull { it.id == sel.trackId }
      ?.clips
      ?.firstOrNull { it.id == sel.clipId }
  }

  fun selectedTrack(): TimelineTrack? {
    val sel = _selection.value ?: return null
    return _project.value.tracks.firstOrNull { it.id == sel.trackId }
  }

  fun togglePlayPause() = playbackEngine.togglePlayPause()
  fun pausePlayback() = playbackEngine.pause()
  fun seekTo(ms: Long) = playbackEngine.seekTo(ms)
  fun stepFrame(delta: Int) = playbackEngine.stepFrame(delta)

  // --- Undo / Redo ---

  fun undo() {
    if (undoStack.isEmpty()) return
    playbackEngine.pause()
    redoStack.addLast(_project.value)
    val prev = undoStack.removeLast()
    applyProjectState(prev, recordUndo = false, forceReload = true)
    updateUndoFlags()
  }

  fun redo() {
    if (redoStack.isEmpty()) return
    playbackEngine.pause()
    undoStack.addLast(_project.value)
    val next = redoStack.removeLast()
    applyProjectState(next, recordUndo = false, forceReload = true)
    updateUndoFlags()
  }

  private fun updateUndoFlags() {
    _canUndo.value = undoStack.isNotEmpty()
    _canRedo.value = redoStack.isNotEmpty()
  }

  fun beginGestureEdit() {
    playbackEngine.pause()
    gestureSnapshot = _project.value
  }

  fun endGestureEdit() {
    val snap = gestureSnapshot ?: return
    gestureSnapshot = null
    if (snap != _project.value) {
      pushUndoSnapshot(snap)
      scheduleAutoSave()
    }
  }

  private fun pushUndoSnapshot(snapshot: TimelineProject) {
    undoStack.addLast(snapshot)
    while (undoStack.size > 40) {
      undoStack.removeFirst()
    }
    redoStack.clear()
    updateUndoFlags()
  }

  private fun applyProjectState(
    updated: TimelineProject,
    recordUndo: Boolean = true,
    forceReload: Boolean = false,
  ) {
    val normalized = normalizeMainTrack(updated)
    if (recordUndo && normalized != _project.value) {
      pushUndoSnapshot(_project.value)
    }
    _project.value = normalized
    playbackEngine.updateProject(normalized, forceReloadMedia = forceReload)
    scheduleAutoSave()
  }

  private fun scheduleAutoSave() {
    autoSaveJob?.cancel()
    autoSaveJob = viewModelScope.launch {
      delay(350L)
      repository.saveProject(_project.value)
    }
  }

  // --- Media Import & Multi-Track Creation ---

  fun importVisualMedia(
    uris: List<Uri>,
    asOverlay: Boolean,
    onComplete: () -> Unit = {},
  ) {
    if (uris.isEmpty()) return
    playbackEngine.pause()
    val projectId = _project.value.id
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val wasEmpty = !_project.value.hasAnyMedia
        val createdClips = uris.map { uri ->
          val displayName = repository.resolveDisplayName(uri, "Clip")
          val meta = assetExtractor.inspectAsset(uri, hintIsAudio = false)
          val localUri = repository.persistPickedMediaLocally(
            projectId = projectId,
            sourceUri = uri,
            fallbackExtension = if (meta.isVideo) "mp4" else "jpg",
          )
          val duration = if (meta.isVideo) meta.durationMs else 5_000L
          TimelineClip(
            kind = if (meta.isVideo) ClipKind.VIDEO else ClipKind.IMAGE,
            label = displayName.substringBeforeLast('.'),
            mediaUri = localUri,
            sourceDurationMs = if (meta.isVideo) duration else 300_000L,
            trimStartMs = 0L,
            trimEndMs = duration,
            scale = if (asOverlay) 0.42f else 1.0f,
            offsetX = if (asOverlay) 0.24f else 0f,
            offsetY = if (asOverlay) -0.22f else 0f,
            sourceHasAudio = meta.isVideo && meta.isAudio,
          )
        }

        val current = _project.value
        val updated = if (!asOverlay) {
          val mainTrack = current.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO }
            ?: TimelineTrack(id = "main_video_track", type = TrackType.MAIN_VIDEO, name = "Main")
          var cursor = mainTrack.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
          val positioned = createdClips.map { clip ->
            val c = clip.copy(timelineStartMs = cursor)
            cursor += c.effectiveDurationMs
            c
          }
          val newMain = mainTrack.copy(clips = mainTrack.clips + positioned)
          val otherTracks = current.tracks.filter { it.id != newMain.id }
          val nextCover = current.coverUri ?: positioned.firstOrNull()?.mediaUri
          current.copy(
            coverUri = nextCover,
            tracks = listOf(newMain) + otherTracks,
          )
        } else {
          val startAt = playheadMs.value
          val newTracks = current.tracks.toMutableList()
          var lastTargetTrackId = ""
          var lastClipId = ""
          createdClips.forEach { clip ->
            val targetTrack = findOrCreateOverlayTrack(newTracks, startAt, clip.effectiveDurationMs)
            val positioned = clip.copy(timelineStartMs = startAt)
            val idx = newTracks.indexOfFirst { it.id == targetTrack.id }
            newTracks[idx] = targetTrack.copy(clips = (targetTrack.clips + positioned).sortedBy { it.timelineStartMs })
            lastTargetTrackId = targetTrack.id
            lastClipId = positioned.id
          }
          _selection.value = EditorSelection(lastTargetTrackId, lastClipId)
          current.copy(tracks = newTracks)
        }

        applyProjectState(updated, recordUndo = true, forceReload = true)
        if (!asOverlay && createdClips.isNotEmpty()) {
          val mainTrackId = updated.mainTrack?.id ?: "main_video_track"
          val firstOrLast = if (wasEmpty) updated.mainTrack?.clips?.firstOrNull()?.id else createdClips.last().id
          if (firstOrLast != null) {
            _selection.value = EditorSelection(mainTrackId, firstOrLast)
          }
          if (wasEmpty) {
            playbackEngine.seekTo(0L)
          }
        }
        onComplete()
      } finally {
        _isImporting.value = false
      }
    }
  }

  fun importAudioMedia(uris: List<Uri>, targetTrackId: String? = null) {
    if (uris.isEmpty()) return
    playbackEngine.pause()
    val projectId = _project.value.id
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val current = _project.value
        val newTracks = current.tracks.toMutableList()
        var lastTrackId = ""
        var lastClipId = ""

        uris.forEach { uri ->
          val displayName = repository.resolveDisplayName(uri, "Audio")
          val meta = assetExtractor.inspectAsset(uri, hintIsAudio = true)
          val localUri = repository.persistPickedMediaLocally(
            projectId = projectId,
            sourceUri = uri,
            fallbackExtension = "m4a",
          )
          val startAt = playheadMs.value
          val clip = TimelineClip(
            kind = ClipKind.AUDIO,
            label = displayName.substringBeforeLast('.'),
            mediaUri = localUri,
            sourceDurationMs = meta.durationMs,
            timelineStartMs = startAt,
            trimStartMs = 0L,
            trimEndMs = meta.durationMs,
          )

          val chosenTrack = if (targetTrackId != null) {
            newTracks.firstOrNull { it.id == targetTrackId }
          } else null

          val track = if (chosenTrack != null && !hasOverlap(chosenTrack, startAt, clip.effectiveDurationMs, null)) {
            chosenTrack
          } else {
            findOrCreateAudioTrack(newTracks, startAt, clip.effectiveDurationMs)
          }
          val idx = newTracks.indexOfFirst { it.id == track.id }
          newTracks[idx] = track.copy(clips = (track.clips + clip).sortedBy { it.timelineStartMs })
          lastTrackId = track.id
          lastClipId = clip.id
        }

        applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
        if (lastTrackId.isNotEmpty()) {
          _selection.value = EditorSelection(lastTrackId, lastClipId)
        }
      } finally {
        _isImporting.value = false
      }
    }
  }

  fun addColorCanvasClip(label: String, topColor: Int, bottomColor: Int, asOverlay: Boolean = false) {
    playbackEngine.pause()
    viewModelScope.launch {
      val uriStr = assetExtractor.createColorCanvasAsset(
        projectId = _project.value.id,
        topColor = topColor,
        bottomColor = bottomColor,
      )
      val clip = TimelineClip(
        kind = ClipKind.IMAGE,
        label = label,
        mediaUri = uriStr,
        sourceDurationMs = 300_000L,
        trimStartMs = 0L,
        trimEndMs = 4_000L,
        scale = if (asOverlay) 0.45f else 1f,
      )
      val current = _project.value
      val newTracks = current.tracks.toMutableList()
      if (!asOverlay) {
        val main = newTracks.first { it.type == TrackType.MAIN_VIDEO }
        val start = main.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
        val positioned = clip.copy(timelineStartMs = start)
        val idx = newTracks.indexOfFirst { it.id == main.id }
        newTracks[idx] = main.copy(clips = main.clips + positioned)
        applyProjectState(
          current.copy(
            coverUri = current.coverUri ?: uriStr,
            tracks = newTracks,
          ),
          recordUndo = true,
          forceReload = true,
        )
        _selection.value = EditorSelection(main.id, positioned.id)
      } else {
        val start = playheadMs.value
        val track = findOrCreateOverlayTrack(newTracks, start, clip.effectiveDurationMs)
        val positioned = clip.copy(timelineStartMs = start)
        val idx = newTracks.indexOfFirst { it.id == track.id }
        newTracks[idx] = track.copy(clips = (track.clips + positioned).sortedBy { it.timelineStartMs })
        applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
        _selection.value = EditorSelection(track.id, positioned.id)
      }
    }
  }

  fun addEmptyAudioTrack() {
    val current = _project.value
    val count = current.tracks.count { it.type == TrackType.AUDIO } + 1
    val newTrack = TimelineTrack(
      id = UUID.randomUUID().toString(),
      type = TrackType.AUDIO,
      name = "Audio $count",
    )
    applyProjectState(current.copy(tracks = current.tracks + newTrack), recordUndo = true)
  }

  fun addEmptyOverlayTrack() {
    val current = _project.value
    val count = current.tracks.count { it.type == TrackType.OVERLAY_VIDEO } + 1
    val newTrack = TimelineTrack(
      id = UUID.randomUUID().toString(),
      type = TrackType.OVERLAY_VIDEO,
      name = "Overlay $count",
    )
    val mainIndex = current.tracks.indexOfFirst { it.type == TrackType.MAIN_VIDEO }
    val mutable = current.tracks.toMutableList()
    val insertIndex = (mainIndex + 1).coerceIn(0, mutable.size)
    mutable.add(insertIndex, newTrack)
    applyProjectState(current.copy(tracks = mutable), recordUndo = true)
  }

  fun addTextClip(
    text: String,
    colorHex: Long = 0xFFFFFFFF,
    bgHex: Long = 0x99090A0F,
    fontSizeSp: Float = 24f,
  ) {
    if (text.isBlank()) return
    val current = _project.value
    val startAt = playheadMs.value
    val clip = TimelineClip(
      kind = ClipKind.TEXT,
      label = text.trim(),
      textContent = text.trim(),
      textColorHex = colorHex,
      textBgHex = bgHex,
      textFontSizeSp = fontSizeSp,
      sourceDurationMs = 300_000L,
      timelineStartMs = startAt,
      trimStartMs = 0L,
      trimEndMs = 3_000L,
      offsetX = 0f,
      offsetY = 0.25f,
    )
    val tracks = current.tracks.toMutableList()
    val target = findOrCreateTrackByType(tracks, TrackType.TEXT, "Text", startAt, clip.effectiveDurationMs)
    val idx = tracks.indexOfFirst { it.id == target.id }
    tracks[idx] = target.copy(clips = (target.clips + clip).sortedBy { it.timelineStartMs })
    applyProjectState(current.copy(tracks = tracks), recordUndo = true)
    _selection.value = EditorSelection(target.id, clip.id)
  }

  fun addStickerClip(symbol: String, label: String) {
    val current = _project.value
    val startAt = playheadMs.value
    val clip = TimelineClip(
      kind = ClipKind.STICKER,
      label = label,
      stickerKey = symbol,
      sourceDurationMs = 300_000L,
      timelineStartMs = startAt,
      trimStartMs = 0L,
      trimEndMs = 3_000L,
      offsetX = 0f,
      offsetY = -0.15f,
    )
    val tracks = current.tracks.toMutableList()
    val target = findOrCreateTrackByType(tracks, TrackType.STICKER, "Sticker", startAt, clip.effectiveDurationMs)
    val idx = tracks.indexOfFirst { it.id == target.id }
    tracks[idx] = target.copy(clips = (target.clips + clip).sortedBy { it.timelineStartMs })
    applyProjectState(current.copy(tracks = tracks), recordUndo = true)
    _selection.value = EditorSelection(target.id, clip.id)
  }

  fun addEffectClip(preset: VideoFilterPreset) {
    val current = _project.value
    val startAt = playheadMs.value
    val clip = TimelineClip(
      kind = ClipKind.EFFECT,
      label = preset.displayName,
      filterPreset = preset,
      sourceDurationMs = 300_000L,
      timelineStartMs = startAt,
      trimStartMs = 0L,
      trimEndMs = 3_000L,
    )
    val tracks = current.tracks.toMutableList()
    val target = findOrCreateTrackByType(tracks, TrackType.EFFECT, "Effects", startAt, clip.effectiveDurationMs)
    val idx = tracks.indexOfFirst { it.id == target.id }
    tracks[idx] = target.copy(clips = (target.clips + clip).sortedBy { it.timelineStartMs })
    applyProjectState(current.copy(tracks = tracks), recordUndo = true)
    _selection.value = EditorSelection(target.id, clip.id)
  }

  // --- Frame-by-Frame Trim (Expand & Contract) + Smooth Slide ---

  fun trimClipLeft(trackId: String, clipId: String, deltaTimelineMs: Long) {
    val result = com.example.editor.model.TimelineOperations.trimClipLeft(
      project = _project.value,
      trackId = trackId,
      clipId = clipId,
      deltaTimelineMs = deltaTimelineMs,
    ) ?: return
    val (updated, seekTargetMs) = result
    applyProjectState(updated, recordUndo = false, forceReload = false)
    playbackEngine.seekTo(seekTargetMs)
  }

  fun trimClipRight(trackId: String, clipId: String, deltaTimelineMs: Long) {
    val result = com.example.editor.model.TimelineOperations.trimClipRight(
      project = _project.value,
      trackId = trackId,
      clipId = clipId,
      deltaTimelineMs = deltaTimelineMs,
    ) ?: return
    val (updated, seekTargetMs) = result
    applyProjectState(updated, recordUndo = false, forceReload = false)
    playbackEngine.seekTo(seekTargetMs)
  }

  fun slideClip(trackId: String, clipId: String, deltaTimelineMs: Long) {
    val result = com.example.editor.model.TimelineOperations.slideClip(
      project = _project.value,
      trackId = trackId,
      clipId = clipId,
      deltaTimelineMs = deltaTimelineMs,
      playheadMs = playheadMs.value,
      snapToFrame = _snapToFrame.value,
    ) ?: return
    val (updated, reloadMedia) = result
    applyProjectState(updated, recordUndo = false, forceReload = reloadMedia)
  }

  // --- Clip Actions (Split, Delete, Duplicate, Speed, Volume, Filter, Text, Transform) ---

  fun splitSelectedOrPlayheadClip() {
    playbackEngine.pause()
    val sel = _selection.value
    val result = com.example.editor.model.TimelineOperations.splitClipAt(
      project = _project.value,
      trackId = sel?.trackId,
      clipId = sel?.clipId,
      playheadMs = playheadMs.value,
    ) ?: return
    val (updated, newSelection) = result
    applyProjectState(updated, recordUndo = true, forceReload = true)
    _selection.value = newSelection
  }

  fun deleteSelectedClip() {
    val sel = _selection.value ?: return
    playbackEngine.pause()
    val current = _project.value
    val trackIdx = current.tracks.indexOfFirst { it.id == sel.trackId }
    if (trackIdx < 0) return
    val track = current.tracks[trackIdx]
    val remaining = track.clips.filterNot { it.id == sel.clipId }
    val updatedTracks = current.tracks.toMutableList()
    if (track.type != TrackType.MAIN_VIDEO && remaining.isEmpty()) {
      // Remove empty secondary track if user deleted its last clip, keeping at least 1 audio/overlay optional
      updatedTracks.removeAt(trackIdx)
    } else {
      updatedTracks[trackIdx] = track.copy(clips = remaining)
    }
    _selection.value = null
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = true)
  }

  fun duplicateSelectedClip() {
    val sel = _selection.value ?: return
    playbackEngine.pause()
    val current = _project.value
    val trackIdx = current.tracks.indexOfFirst { it.id == sel.trackId }
    if (trackIdx < 0) return
    val track = current.tracks[trackIdx]
    val clipIdx = track.clips.indexOfFirst { it.id == sel.clipId }
    if (clipIdx < 0) return
    val clip = track.clips[clipIdx]

    val duplicate = clip.copy(
      id = UUID.randomUUID().toString(),
      timelineStartMs = clip.timelineEndMs,
    )

    val updatedTracks = current.tracks.toMutableList()
    if (track.type == TrackType.MAIN_VIDEO) {
      val updatedClips = track.clips.toMutableList().apply { add(clipIdx + 1, duplicate) }
      updatedTracks[trackIdx] = track.copy(clips = updatedClips)
      applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = true)
      _selection.value = EditorSelection(track.id, duplicate.id)
    } else {
      val target = findOrCreateTrackByType(
        tracks = updatedTracks,
        type = track.type,
        prefix = track.type.name.lowercase().replaceFirstChar { it.uppercase() },
        startMs = duplicate.timelineStartMs,
        durationMs = duplicate.effectiveDurationMs,
      )
      val tIdx = updatedTracks.indexOfFirst { it.id == target.id }
      updatedTracks[tIdx] = target.copy(clips = (target.clips + duplicate).sortedBy { it.timelineStartMs })
      applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = true)
      _selection.value = EditorSelection(target.id, duplicate.id)
    }
  }

  fun updateSelectedClip(recordUndo: Boolean = true, transform: (TimelineClip) -> TimelineClip) {
    val sel = _selection.value ?: return
    val current = _project.value
    val trackIdx = current.tracks.indexOfFirst { it.id == sel.trackId }
    if (trackIdx < 0) return
    val track = current.tracks[trackIdx]
    val clipIdx = track.clips.indexOfFirst { it.id == sel.clipId }
    if (clipIdx < 0) return

    val updatedClip = transform(track.clips[clipIdx])
    val updatedClips = track.clips.toMutableList().apply { set(clipIdx, updatedClip) }
    val updatedTracks = current.tracks.toMutableList().apply {
      set(trackIdx, track.copy(clips = updatedClips))
    }
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = recordUndo, forceReload = false)
  }

  fun toggleTrackMute(trackId: String) {
    val current = _project.value
    val idx = current.tracks.indexOfFirst { it.id == trackId }
    if (idx < 0) return
    val track = current.tracks[idx]
    val updatedTracks = current.tracks.toMutableList().apply {
      set(idx, track.copy(isMuted = !track.isMuted))
    }
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = false)
  }

  fun toggleMainTrackMute() {
    val mainId = _project.value.mainTrack?.id ?: return
    toggleTrackMute(mainId)
  }

  fun setAspectRatio(ratio: AspectRatioOption) {
    applyProjectState(_project.value.copy(aspectRatio = ratio), recordUndo = true)
  }

  fun setExportResolution(resolution: ExportResolution, fps: Int) {
    applyProjectState(_project.value.copy(resolution = resolution, fps = fps), recordUndo = true)
  }

  fun setCoverAtPlayhead() {
    val currentMs = playheadMs.value
    val activeVisual = _project.value.mainTrack?.clips?.firstOrNull {
      currentMs >= it.timelineStartMs && currentMs <= it.timelineEndMs
    } ?: _project.value.mainTrack?.clips?.firstOrNull()
    applyProjectState(
      _project.value.copy(
        coverTimestampMs = currentMs,
        coverUri = activeVisual?.mediaUri ?: _project.value.coverUri,
      ),
      recordUndo = true,
    )
  }

  fun renameProject(newTitle: String) {
    if (newTitle.isBlank()) return
    applyProjectState(_project.value.copy(title = newTitle.trim()), recordUndo = true)
  }

  fun startExport() {
    playbackEngine.pause()
    exportManager.startExport(_project.value)
  }

  fun cancelExport() = exportManager.cancelExport()
  fun resetExportState() = exportManager.resetState()

  // --- Track Helpers ---

  private fun normalizeMainTrack(project: TimelineProject): TimelineProject {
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

  private fun hasOverlap(
    track: TimelineTrack,
    startMs: Long,
    durationMs: Long,
    ignoreClipId: String?,
  ): Boolean {
    val endMs = startMs + durationMs
    return track.clips.any { existing ->
      existing.id != ignoreClipId && startMs < existing.timelineEndMs && endMs > existing.timelineStartMs
    }
  }

  private fun findOrCreateOverlayTrack(
    tracks: MutableList<TimelineTrack>,
    startMs: Long,
    durationMs: Long,
  ): TimelineTrack = findOrCreateTrackByType(tracks, TrackType.OVERLAY_VIDEO, "Overlay", startMs, durationMs)

  private fun findOrCreateAudioTrack(
    tracks: MutableList<TimelineTrack>,
    startMs: Long,
    durationMs: Long,
  ): TimelineTrack = findOrCreateTrackByType(tracks, TrackType.AUDIO, "Audio", startMs, durationMs)

  private fun findOrCreateTrackByType(
    tracks: MutableList<TimelineTrack>,
    type: TrackType,
    prefix: String,
    startMs: Long,
    durationMs: Long,
  ): TimelineTrack {
    val existing = tracks.firstOrNull { it.type == type && !hasOverlap(it, startMs, durationMs, null) }
    if (existing != null) return existing

    val count = tracks.count { it.type == type } + 1
    val created = TimelineTrack(
      id = UUID.randomUUID().toString(),
      type = type,
      name = "$prefix $count",
    )
    if (type == TrackType.OVERLAY_VIDEO) {
      val mainIdx = tracks.indexOfFirst { it.type == TrackType.MAIN_VIDEO }
      val insertAt = (mainIdx + 1).coerceIn(0, tracks.size)
      tracks.add(insertAt, created)
    } else {
      tracks.add(created)
    }
    return created
  }

  override fun onCleared() {
    playbackEngine.release()
    exportManager.cancelExport()
    super.onCleared()
  }
}
