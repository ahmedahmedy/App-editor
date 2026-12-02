package com.example.editor.viewmodel

import android.app.Application
import android.net.Uri
import android.view.TextureView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.data.AppDatabase
import com.example.editor.data.ProjectRepository
import com.example.editor.data.StudioSettingsStore
import com.example.editor.media.AudioSynthesisEngine
import com.example.editor.media.BuiltInAudioItem
import com.example.editor.media.MediaAssetExtractor
import com.example.editor.media.MediaProcessingTools
import com.example.editor.media.PlaybackEngine
import com.example.editor.media.VideoExportManager
import com.example.editor.media.VoiceoverRecorder
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorSelection
import com.example.editor.model.EditorTool
import com.example.editor.model.ExportResolution
import com.example.editor.model.ExportState
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineOperations
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.ToolCategory
import com.example.editor.model.TrackType
import com.example.editor.model.VideoFilterPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToLong

class EditorViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = ProjectRepository(
    context = application,
    projectDao = AppDatabase.getInstance(application).projectDao(),
  )
  val assetExtractor = MediaAssetExtractor(application)
  val playbackEngine = PlaybackEngine(application, viewModelScope)
  val exportManager = VideoExportManager(application)
  private val voiceoverRecorder = VoiceoverRecorder(application)

  private val _project = MutableStateFlow(TimelineProject())
  val project: StateFlow<TimelineProject> = _project.asStateFlow()

  val playheadMs: StateFlow<Long> = playbackEngine.playheadMs
  val isPlaying: StateFlow<Boolean> = playbackEngine.isPlaying
  val activeMainImageClip: StateFlow<TimelineClip?> = playbackEngine.activeMainImageClip
  val activeOverlayImageClip: StateFlow<TimelineClip?> = playbackEngine.activeOverlayImageClip
  val activeOverlayVideoClip: StateFlow<TimelineClip?> = playbackEngine.activeOverlayVideoClip
  val activeMainVideoClip: StateFlow<TimelineClip?> = playbackEngine.activeMainVideoClip
  val mainVideoAspectRatio: StateFlow<Float?> = playbackEngine.mainVideoAspectRatio
  val overlayVideoAspectRatio: StateFlow<Float?> = playbackEngine.overlayVideoAspectRatio
  val playbackError: StateFlow<String?> = playbackEngine.playbackError
  val exportState: StateFlow<ExportState> = exportManager.exportState

  private val _selection = MutableStateFlow<EditorSelection?>(null)
  val selection: StateFlow<EditorSelection?> = _selection.asStateFlow()

  private val _multiSelection = MutableStateFlow<Set<EditorSelection>>(emptySet())
  val multiSelection: StateFlow<Set<EditorSelection>> = _multiSelection.asStateFlow()

  private val _multiSelectMode = MutableStateFlow(false)
  val multiSelectMode: StateFlow<Boolean> = _multiSelectMode.asStateFlow()

  private val _timelinePxPerSec = MutableStateFlow(84f)
  val timelinePxPerSec: StateFlow<Float> = _timelinePxPerSec.asStateFlow()

  private val _snapToFrame = MutableStateFlow(StudioSettingsStore(application).load().snapToFrameByDefault)
  val snapToFrame: StateFlow<Boolean> = _snapToFrame.asStateFlow()

  private val _isFullscreen = MutableStateFlow(false)
  val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

  private val _activeTool = MutableStateFlow(ToolCategory.EDIT)
  val activeTool: StateFlow<ToolCategory> = _activeTool.asStateFlow()

  private val _activePanelTool = MutableStateFlow<EditorTool?>(null)
  val activePanelTool: StateFlow<EditorTool?> = _activePanelTool.asStateFlow()

  private val _isImporting = MutableStateFlow(false)
  val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

  private val _processingMessage = MutableStateFlow<String?>(null)
  val processingMessage: StateFlow<String?> = _processingMessage.asStateFlow()

  private val _isRecordingVoiceover = MutableStateFlow(false)
  val isRecordingVoiceover: StateFlow<Boolean> = _isRecordingVoiceover.asStateFlow()

  private val _voiceoverElapsedMs = MutableStateFlow(0L)
  val voiceoverElapsedMs: StateFlow<Long> = _voiceoverElapsedMs.asStateFlow()

  private val _voiceoverAmplitude = MutableStateFlow(0.08f)
  val voiceoverAmplitude: StateFlow<Float> = _voiceoverAmplitude.asStateFlow()

  private var voiceoverStartTimelineMs = 0L
  private var voiceoverMeterJob: Job? = null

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
      _multiSelection.value = emptySet()
      _multiSelectMode.value = false
      _activePanelTool.value = null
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

  fun openPanelTool(tool: EditorTool?) {
    endGestureEdit()
    if (tool != null) {
      beginGestureEdit()
    }
    _activePanelTool.value = tool
  }

  fun closePanelTool() {
    endGestureEdit()
    _activePanelTool.value = null
  }

  fun cancelPanelTool() {
    val snap = gestureSnapshot
    gestureSnapshot = null
    if (snap != null && snap != _project.value) {
      applyProjectState(snap, recordUndo = false, forceReload = false)
    }
    _activePanelTool.value = null
  }

  fun switchFilterStudioTab(tool: EditorTool) {
    if (gestureSnapshot == null) {
      beginGestureEdit()
    }
    _activePanelTool.value = tool
  }

  fun toggleMultiSelectMode() {
    val next = !_multiSelectMode.value
    _multiSelectMode.value = next
    if (next) {
      val cur = _selection.value
      if (cur != null) {
        _multiSelection.value = _multiSelection.value + cur
      }
    } else {
      val cur = _selection.value
      _multiSelection.value = if (cur != null) setOf(cur) else emptySet()
    }
  }

  fun selectClip(trackId: String, clipId: String) {
    val tapped = EditorSelection(trackId, clipId)
    if (_multiSelectMode.value) {
      val currentSet = _multiSelection.value.toMutableSet()
      if (tapped in currentSet) {
        currentSet.remove(tapped)
        _multiSelection.value = currentSet
        if (_selection.value == tapped) {
          _selection.value = currentSet.lastOrNull()
        }
      } else {
        currentSet.add(tapped)
        _multiSelection.value = currentSet
        _selection.value = tapped
      }
    } else {
      _selection.value = tapped
      _multiSelection.value = setOf(tapped)
    }
  }

  fun clearSelection() {
    _selection.value = null
    _multiSelection.value = emptySet()
    _multiSelectMode.value = false
  }

  fun selectMainClipAtPlayhead(): Boolean {
    val mainTrack = _project.value.mainTrack ?: return false
    val currentMs = playheadMs.value
    val target = mainTrack.clips.firstOrNull {
      currentMs >= it.timelineStartMs && currentMs < it.timelineEndMs
    } ?: mainTrack.clips.firstOrNull() ?: return false
    val sel = EditorSelection(mainTrack.id, target.id)
    _selection.value = sel
    _multiSelection.value = setOf(sel)
    return true
  }

  fun selectAudioClipAtPlayheadOrFirst(): Boolean {
    val currentMs = playheadMs.value
    val audioTracks = _project.value.tracks.filter { it.type == TrackType.AUDIO }
    val atPlayhead = audioTracks.asSequence()
      .flatMap { t -> t.clips.asSequence().map { t to it } }
      .firstOrNull { (_, c) -> currentMs >= c.timelineStartMs && currentMs < c.timelineEndMs }
      ?: audioTracks.asSequence()
        .flatMap { t -> t.clips.asSequence().map { t to it } }
        .firstOrNull()
      ?: return false
    val sel = EditorSelection(atPlayhead.first.id, atPlayhead.second.id)
    _selection.value = sel
    _multiSelection.value = setOf(sel)
    return true
  }

  fun ensureTargetClipSelected(preferAudio: Boolean = false): TimelineClip? {
    val existing = selectedClip()
    if (existing != null) {
      if (!preferAudio || existing.kind == ClipKind.AUDIO) return existing
    }
    if (preferAudio && selectAudioClipAtPlayheadOrFirst()) {
      return selectedClip()
    }
    val currentMs = playheadMs.value
    val overlayMatch = _project.value.tracks
      .filter { it.type == TrackType.OVERLAY_VIDEO }
      .asSequence()
      .flatMap { t -> t.clips.asSequence().map { t to it } }
      .firstOrNull { (_, c) -> currentMs >= c.timelineStartMs && currentMs < c.timelineEndMs }
    if (existing == null && overlayMatch == null) {
      selectMainClipAtPlayhead()
    } else if (existing == null && overlayMatch != null) {
      // Prefer main clip if playhead is on main; only auto-select main first
      if (!selectMainClipAtPlayhead()) {
        val sel = EditorSelection(overlayMatch.first.id, overlayMatch.second.id)
        _selection.value = sel
        _multiSelection.value = setOf(sel)
      }
    }
    return selectedClip()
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
  fun beginScrubbing() = playbackEngine.beginScrubbing()
  fun endScrubbing() = playbackEngine.endScrubbing()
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
      val pendingSnap = gestureSnapshot
      gestureSnapshot = null
      if (pendingSnap != null && pendingSnap != _project.value) {
        pushUndoSnapshot(pendingSnap)
      }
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
            originalMediaUri = localUri,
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
          val sel = EditorSelection(lastTargetTrackId, lastClipId)
          _selection.value = sel
          _multiSelection.value = setOf(sel)
          current.copy(tracks = newTracks)
        }

        applyProjectState(updated, recordUndo = true, forceReload = true)
        if (!asOverlay && createdClips.isNotEmpty()) {
          val mainTrackId = updated.mainTrack?.id ?: "main_video_track"
          val firstOrLast = if (wasEmpty) updated.mainTrack?.clips?.firstOrNull()?.id else createdClips.last().id
          if (firstOrLast != null) {
            val sel = EditorSelection(mainTrackId, firstOrLast)
            _selection.value = sel
            _multiSelection.value = setOf(sel)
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

  fun replaceSelectedClipMedia(uri: Uri, onComplete: (Boolean) -> Unit = {}) {
    val sel = _selection.value ?: return
    val currentClip = selectedClip() ?: return
    playbackEngine.pause()
    val projectId = _project.value.id
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val isAudioClip = currentClip.kind == ClipKind.AUDIO
        val displayName = repository.resolveDisplayName(uri, currentClip.label)
        val meta = assetExtractor.inspectAsset(uri, hintIsAudio = isAudioClip)
        val localUri = repository.persistPickedMediaLocally(
          projectId = projectId,
          sourceUri = uri,
          fallbackExtension = when {
            isAudioClip -> "m4a"
            meta.isVideo -> "mp4"
            else -> "jpg"
          },
        )
        val targetDuration = if (meta.isVideo || isAudioClip) meta.durationMs else currentClip.effectiveDurationMs
        val newTrimEnd = targetDuration.coerceAtLeast(300L)
        updateSelectedClip(recordUndo = true, forceReload = true) { old ->
          old.copy(
            kind = when {
              isAudioClip -> ClipKind.AUDIO
              meta.isVideo -> ClipKind.VIDEO
              else -> ClipKind.IMAGE
            },
            label = displayName.substringBeforeLast('.'),
            mediaUri = localUri,
            originalMediaUri = localUri,
            isReversed = false,
            sourceDurationMs = if (meta.isVideo || isAudioClip) targetDuration else 300_000L,
            trimStartMs = 0L,
            trimEndMs = newTrimEnd,
            sourceHasAudio = meta.isVideo && meta.isAudio,
          )
        }
        onComplete(true)
      } catch (_: Throwable) {
        onComplete(false)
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
            originalMediaUri = localUri,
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
          val sel = EditorSelection(lastTrackId, lastClipId)
          _selection.value = sel
          _multiSelection.value = setOf(sel)
        }
      } finally {
        _isImporting.value = false
      }
    }
  }

  fun addBuiltInAudio(item: BuiltInAudioItem, onAdded: () -> Unit = {}) {
    playbackEngine.pause()
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val (wavUri, durationMs) = AudioSynthesisEngine.ensureBuiltInWavUri(getApplication(), item)
        val current = _project.value
        val newTracks = current.tracks.toMutableList()
        val startAt = playheadMs.value
        val clip = TimelineClip(
          kind = ClipKind.AUDIO,
          label = item.title,
          mediaUri = wavUri,
          originalMediaUri = wavUri,
          sourceDurationMs = durationMs,
          timelineStartMs = startAt,
          trimStartMs = 0L,
          trimEndMs = durationMs,
        )
        val track = findOrCreateAudioTrack(newTracks, startAt, clip.effectiveDurationMs)
        val idx = newTracks.indexOfFirst { it.id == track.id }
        newTracks[idx] = track.copy(clips = (track.clips + clip).sortedBy { it.timelineStartMs })
        applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
        val sel = EditorSelection(track.id, clip.id)
        _selection.value = sel
        _multiSelection.value = setOf(sel)
        onAdded()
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
        originalMediaUri = uriStr,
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
        val sel = EditorSelection(main.id, positioned.id)
        _selection.value = sel
        _multiSelection.value = setOf(sel)
      } else {
        val start = playheadMs.value
        val track = findOrCreateOverlayTrack(newTracks, start, clip.effectiveDurationMs)
        val positioned = clip.copy(timelineStartMs = start)
        val idx = newTracks.indexOfFirst { it.id == track.id }
        newTracks[idx] = track.copy(clips = (track.clips + positioned).sortedBy { it.timelineStartMs })
        applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
        val sel = EditorSelection(track.id, positioned.id)
        _selection.value = sel
        _multiSelection.value = setOf(sel)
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
    val sel = EditorSelection(target.id, clip.id)
    _selection.value = sel
    _multiSelection.value = setOf(sel)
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
    val sel = EditorSelection(target.id, clip.id)
    _selection.value = sel
    _multiSelection.value = setOf(sel)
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
    val sel = EditorSelection(target.id, clip.id)
    _selection.value = sel
    _multiSelection.value = setOf(sel)
  }

  // --- Voiceover Recording ---

  fun startVoiceoverRecording(onError: (String) -> Unit) {
    playbackEngine.pause()
    val result = voiceoverRecorder.start(_project.value.id)
    if (result.isFailure) {
      onError(result.exceptionOrNull()?.localizedMessage ?: "Microphone unavailable.")
      return
    }
    voiceoverStartTimelineMs = playheadMs.value
    _isRecordingVoiceover.value = true
    _voiceoverElapsedMs.value = 0L
    voiceoverMeterJob?.cancel()
    voiceoverMeterJob = viewModelScope.launch {
      val startReal = System.currentTimeMillis()
      while (isActive && _isRecordingVoiceover.value) {
        val elapsed = System.currentTimeMillis() - startReal
        _voiceoverElapsedMs.value = elapsed
        _voiceoverAmplitude.value = voiceoverRecorder.readNormalizedAmplitude()
        delay(60L)
      }
    }
  }

  fun stopVoiceoverRecording(onSaved: (Boolean) -> Unit = {}) {
    if (!_isRecordingVoiceover.value) return
    _isRecordingVoiceover.value = false
    voiceoverMeterJob?.cancel()
    voiceoverMeterJob = null
    val recordedDuration = _voiceoverElapsedMs.value.coerceAtLeast(300L)
    _voiceoverElapsedMs.value = 0L
    _voiceoverAmplitude.value = 0.08f

    val file = voiceoverRecorder.stopAndCommit()
    if (file == null) {
      onSaved(false)
      return
    }

    viewModelScope.launch {
      val uriStr = Uri.fromFile(file).toString()
      val meta = assetExtractor.inspectAsset(Uri.fromFile(file), hintIsAudio = true)
      val finalDur = maxOf(meta.durationMs, recordedDuration).coerceAtLeast(300L)
      val current = _project.value
      val newTracks = current.tracks.toMutableList()
      val startAt = voiceoverStartTimelineMs.coerceAtLeast(0L)
      val clip = TimelineClip(
        kind = ClipKind.AUDIO,
        label = "Voiceover",
        mediaUri = uriStr,
        originalMediaUri = uriStr,
        sourceDurationMs = finalDur,
        timelineStartMs = startAt,
        trimStartMs = 0L,
        trimEndMs = finalDur,
      )
      val track = findOrCreateAudioTrack(newTracks, startAt, clip.effectiveDurationMs)
      val idx = newTracks.indexOfFirst { it.id == track.id }
      newTracks[idx] = track.copy(clips = (track.clips + clip).sortedBy { it.timelineStartMs })
      applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
      val sel = EditorSelection(track.id, clip.id)
      _selection.value = sel
      _multiSelection.value = setOf(sel)
      onSaved(true)
    }
  }

  fun cancelVoiceoverRecording() {
    _isRecordingVoiceover.value = false
    voiceoverMeterJob?.cancel()
    voiceoverMeterJob = null
    _voiceoverElapsedMs.value = 0L
    _voiceoverAmplitude.value = 0.08f
    voiceoverRecorder.stopAndDiscard()
  }

  // --- Pro Processing Operations (Reverse, Freeze Frame, Extract Audio, Sync) ---

  fun reverseSelectedClip(onStatus: (String) -> Unit) {
    val clip = ensureTargetClipSelected(preferAudio = false)
    if (clip == null || clip.kind != ClipKind.VIDEO || clip.mediaUri.isNullOrBlank()) {
      onStatus("Select a video clip to reverse.")
      return
    }
    playbackEngine.pause()

    // Non-destructive toggle back if already reversed and original exists
    if (clip.isReversed && !clip.originalMediaUri.isNullOrBlank()) {
      updateSelectedClip(recordUndo = true, forceReload = true) { c ->
        c.copy(
          mediaUri = c.originalMediaUri,
          isReversed = false,
        )
      }
      onStatus("Restored original forward playback")
      return
    }

    val sourceUri = clip.originalMediaUri ?: clip.mediaUri
    viewModelScope.launch {
      _processingMessage.value = "Reversing video frames (0%)..."
      val res = MediaProcessingTools.reverseVideoClip(
        context = getApplication(),
        mediaUriStr = sourceUri,
        projectId = _project.value.id,
        trimStartMs = clip.trimStartMs,
        trimEndMs = clip.trimEndMs,
        onProgress = { pct -> _processingMessage.value = "Reversing video frames ($pct%)..." },
      )
      _processingMessage.value = null
      res.onSuccess { (revUri, revDurMs) ->
        updateSelectedClip(recordUndo = true, forceReload = true) { c ->
          c.copy(
            originalMediaUri = c.originalMediaUri ?: c.mediaUri,
            mediaUri = revUri,
            isReversed = true,
            sourceDurationMs = revDurMs,
            trimStartMs = 0L,
            trimEndMs = revDurMs,
            sourceHasAudio = false,
          )
        }
        onStatus("Video reversed")
      }.onFailure { err ->
        onStatus(err.localizedMessage ?: "Could not reverse video clip.")
      }
    }
  }

  fun createFreezeFrameAtPlayhead(onStatus: (String) -> Unit) {
    val clip = ensureTargetClipSelected(preferAudio = false)
    val track = selectedTrack()
    if (clip == null || track == null || clip.mediaUri.isNullOrBlank()) {
      onStatus("Add a video or image clip first.")
      return
    }
    playbackEngine.pause()
    val currentPlayhead = playheadMs.value
    val sourceMs = if (clip.kind == ClipKind.IMAGE) {
      0L
    } else {
      (clip.trimStartMs + ((currentPlayhead - clip.timelineStartMs).coerceAtLeast(0L) * clip.speed).roundToLong())
        .coerceIn(clip.trimStartMs, clip.trimEndMs)
    }

    viewModelScope.launch {
      _processingMessage.value = "Capturing freeze frame..."
      val freezeUri = if (clip.kind == ClipKind.IMAGE) {
        clip.mediaUri
      } else {
        MediaProcessingTools.extractFreezeFramePng(
          context = getApplication(),
          mediaUriStr = clip.mediaUri,
          sourceTimeMs = sourceMs,
          projectId = _project.value.id,
        )
      }
      _processingMessage.value = null

      if (freezeUri == null) {
        onStatus("Could not capture freeze frame.")
        return@launch
      }

      val freezeClip = TimelineClip(
        kind = ClipKind.IMAGE,
        label = "${clip.label} Freeze",
        mediaUri = freezeUri,
        originalMediaUri = freezeUri,
        sourceDurationMs = 300_000L,
        timelineStartMs = currentPlayhead,
        trimStartMs = 0L,
        trimEndMs = 3_000L,
        rotationDegrees = clip.rotationDegrees,
        flipHorizontal = clip.flipHorizontal,
        flipVertical = clip.flipVertical,
        filterPreset = clip.filterPreset,
        sourceHasAudio = false,
      )

      val canSplit = currentPlayhead > clip.timelineStartMs + 120L && currentPlayhead < clip.timelineEndMs - 120L
      val baseProject = if (canSplit) {
        TimelineOperations.splitClipAt(_project.value, track.id, clip.id, currentPlayhead)?.first ?: _project.value
      } else {
        _project.value
      }

      val tIdx = baseProject.tracks.indexOfFirst { it.id == track.id }
      if (tIdx < 0) return@launch
      val targetTrack = baseProject.tracks[tIdx]
      val insertIdx = if (canSplit) {
        (targetTrack.clips.indexOfFirst { it.timelineStartMs >= currentPlayhead }).coerceAtLeast(0)
      } else {
        val origIdx = targetTrack.clips.indexOfFirst { it.id == clip.id }
        if (origIdx >= 0) origIdx + 1 else targetTrack.clips.size
      }

      val mutableClips = targetTrack.clips.toMutableList().apply { add(insertIdx, freezeClip) }
      val updatedTracks = baseProject.tracks.toMutableList().apply {
        set(tIdx, targetTrack.copy(clips = mutableClips))
      }
      applyProjectState(baseProject.copy(tracks = updatedTracks), recordUndo = true, forceReload = true)
      val sel = EditorSelection(targetTrack.id, freezeClip.id)
      _selection.value = sel
      _multiSelection.value = setOf(sel)
      onStatus("Freeze frame inserted (3.0s)")
    }
  }

  fun extractAudioFromSelectedClip(onStatus: (String) -> Unit) {
    val clip = ensureTargetClipSelected(preferAudio = false)
    val track = selectedTrack()
    if (clip == null || track == null || clip.kind != ClipKind.VIDEO || clip.mediaUri.isNullOrBlank()) {
      onStatus("Select a video clip to extract audio from.")
      return
    }
    if (!clip.sourceHasAudio) {
      onStatus("Selected video clip has no audio track.")
      return
    }
    playbackEngine.pause()

    viewModelScope.launch {
      _processingMessage.value = "Extracting audio track..."
      val res = MediaProcessingTools.extractAudioToM4a(
        context = getApplication(),
        mediaUriStr = clip.mediaUri,
        projectId = _project.value.id,
        trimStartMs = clip.trimStartMs,
        trimEndMs = clip.trimEndMs,
      )
      _processingMessage.value = null

      res.onSuccess { (audioUri, durMs) ->
        val current = _project.value
        val newTracks = current.tracks.toMutableList()
        // Mute source video clip cleanly so audio doesn't double up
        val vTrackIdx = newTracks.indexOfFirst { it.id == track.id }
        if (vTrackIdx >= 0) {
          val vTrack = newTracks[vTrackIdx]
          newTracks[vTrackIdx] = vTrack.copy(
            clips = vTrack.clips.map { if (it.id == clip.id) it.copy(isMuted = true) else it }
          )
        }
        val audioClip = TimelineClip(
          kind = ClipKind.AUDIO,
          label = "${clip.label} Audio",
          mediaUri = audioUri,
          originalMediaUri = audioUri,
          sourceDurationMs = durMs,
          timelineStartMs = clip.timelineStartMs,
          trimStartMs = 0L,
          trimEndMs = durMs,
          speed = clip.speed,
          volume = clip.volume,
          fadeInMs = clip.fadeInMs,
          fadeOutMs = clip.fadeOutMs,
        )
        val aTrack = findOrCreateAudioTrack(newTracks, audioClip.timelineStartMs, audioClip.effectiveDurationMs)
        val aIdx = newTracks.indexOfFirst { it.id == aTrack.id }
        newTracks[aIdx] = aTrack.copy(clips = (aTrack.clips + audioClip).sortedBy { it.timelineStartMs })
        applyProjectState(current.copy(tracks = newTracks), recordUndo = true, forceReload = true)
        val sel = EditorSelection(aTrack.id, audioClip.id)
        _selection.value = sel
        _multiSelection.value = setOf(sel)
        onStatus("Audio extracted to ${aTrack.name}")
      }.onFailure { err ->
        onStatus(err.localizedMessage ?: "Audio extraction failed.")
      }
    }
  }

  fun snapSelectedAudioToPlayhead(onStatus: (String) -> Unit = {}) {
    val clip = ensureTargetClipSelected(preferAudio = true)
    if (clip == null || clip.kind != ClipKind.AUDIO) {
      onStatus("Select an audio clip first.")
      return
    }
    val delta = playheadMs.value - clip.timelineStartMs
    val moved = TimelineOperations.slideClip(
      project = _project.value,
      trackId = _selection.value?.trackId ?: return,
      clipId = clip.id,
      deltaTimelineMs = delta,
      playheadMs = playheadMs.value,
      snapToFrame = false,
    ) ?: return
    applyProjectState(moved.first, recordUndo = true, forceReload = false)
    onStatus("Audio synced to playhead")
  }

  fun alignSelectedAudioToMainClip(onStatus: (String) -> Unit = {}) {
    val clip = ensureTargetClipSelected(preferAudio = true)
    if (clip == null || clip.kind != ClipKind.AUDIO) {
      onStatus("Select an audio clip first.")
      return
    }
    val currentMs = playheadMs.value
    val mainClip = _project.value.mainTrack?.clips?.firstOrNull {
      currentMs >= it.timelineStartMs && currentMs < it.timelineEndMs
    } ?: _project.value.mainTrack?.clips?.firstOrNull() ?: return

    val delta = mainClip.timelineStartMs - clip.timelineStartMs
    val moved = TimelineOperations.slideClip(
      project = _project.value,
      trackId = _selection.value?.trackId ?: return,
      clipId = clip.id,
      deltaTimelineMs = delta,
      playheadMs = playheadMs.value,
      snapToFrame = false,
    ) ?: return
    applyProjectState(moved.first, recordUndo = true, forceReload = false)
    onStatus("Aligned to ${mainClip.label}")
  }

  fun shiftSelectedAudioBy(deltaMs: Long) {
    val clip = ensureTargetClipSelected(preferAudio = true) ?: return
    if (clip.kind != ClipKind.AUDIO) return
    val trackId = _selection.value?.trackId ?: return
    val moved = TimelineOperations.slideClip(
      project = _project.value,
      trackId = trackId,
      clipId = clip.id,
      deltaTimelineMs = deltaMs,
      playheadMs = playheadMs.value,
      snapToFrame = false,
    ) ?: return
    applyProjectState(moved.first, recordUndo = true, forceReload = false)
  }

  fun autoBeatAlignSelectedAudio(onStatus: (String) -> Unit) {
    val clip = ensureTargetClipSelected(preferAudio = true)
    val trackId = _selection.value?.trackId
    if (clip == null || trackId == null || clip.kind != ClipKind.AUDIO || clip.mediaUri.isNullOrBlank()) {
      onStatus("Select an audio clip for beat alignment.")
      return
    }
    viewModelScope.launch {
      val peakSourceMs = assetExtractor.findPeakTimestampMs(clip.mediaUri, clip.trimStartMs, clip.trimEndMs)
      val peakTimelineOffset = ((peakSourceMs - clip.trimStartMs) / clip.speed).roundToLong()
      val desiredStart = (playheadMs.value - peakTimelineOffset).coerceAtLeast(0L)
      val delta = desiredStart - clip.timelineStartMs
      val moved = TimelineOperations.slideClip(
        project = _project.value,
        trackId = trackId,
        clipId = clip.id,
        deltaTimelineMs = delta,
        playheadMs = playheadMs.value,
        snapToFrame = false,
      )
      if (moved != null) {
        applyProjectState(moved.first, recordUndo = true, forceReload = false)
        onStatus("Audio peak aligned to playhead")
      }
    }
  }

  // --- Frame-by-Frame Trim (Expand & Contract) + Smooth Slide ---

  fun trimClipLeft(trackId: String, clipId: String, deltaTimelineMs: Long) {
    val result = TimelineOperations.trimClipLeft(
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
    val result = TimelineOperations.trimClipRight(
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
    val result = TimelineOperations.slideClip(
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

  // --- Clip Actions (Split, Delete, Copy/Duplicate, Batch Multi-Clip Actions) ---

  fun splitSelectedOrPlayheadClip(): Boolean {
    playbackEngine.pause()
    val sel = _selection.value
    val result = TimelineOperations.splitClipAt(
      project = _project.value,
      trackId = sel?.trackId,
      clipId = sel?.clipId,
      playheadMs = playheadMs.value,
    ) ?: return false
    val (updated, newSelection) = result
    applyProjectState(updated, recordUndo = true, forceReload = true)
    _selection.value = newSelection
    _multiSelection.value = setOf(newSelection)
    return true
  }

  fun deleteSelectedClip() {
    val targets = if (_multiSelection.value.isNotEmpty()) {
      _multiSelection.value
    } else {
      listOfNotNull(_selection.value).toSet()
    }
    if (targets.isEmpty()) return

    playbackEngine.pause()
    val targetIdsByTrack = targets.groupBy({ it.trackId }, { it.clipId })
    val current = _project.value
    val updatedTracks = mutableListOf<TimelineTrack>()

    current.tracks.forEach { track ->
      val idsToRemove = targetIdsByTrack[track.id]?.toSet().orEmpty()
      if (idsToRemove.isEmpty()) {
        updatedTracks.add(track)
      } else {
        val remaining = track.clips.filterNot { it.id in idsToRemove }
        if (track.type == TrackType.MAIN_VIDEO || remaining.isNotEmpty()) {
          updatedTracks.add(track.copy(clips = remaining))
        }
      }
    }
    _selection.value = null
    _multiSelection.value = emptySet()
    _multiSelectMode.value = false
    _activePanelTool.value = null
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = true)
  }

  fun duplicateSelectedClip() {
    val targets = if (_multiSelection.value.size > 1) {
      _multiSelection.value.toList()
    } else {
      listOfNotNull(_selection.value)
    }
    if (targets.isEmpty()) return
    playbackEngine.pause()

    var current = _project.value
    val newSelectionSet = mutableSetOf<EditorSelection>()
    var lastSelection: EditorSelection? = null

    targets.forEach { sel ->
      val trackIdx = current.tracks.indexOfFirst { it.id == sel.trackId }
      if (trackIdx < 0) return@forEach
      val track = current.tracks[trackIdx]
      val clipIdx = track.clips.indexOfFirst { it.id == sel.clipId }
      if (clipIdx < 0) return@forEach
      val clip = track.clips[clipIdx]

      val duplicate = clip.copy(
        id = UUID.randomUUID().toString(),
        timelineStartMs = clip.timelineEndMs,
      )
      val updatedTracks = current.tracks.toMutableList()
      if (track.type == TrackType.MAIN_VIDEO) {
        val updatedClips = track.clips.toMutableList().apply { add(clipIdx + 1, duplicate) }
        updatedTracks[trackIdx] = track.copy(clips = updatedClips)
        current = normalizeMainTrack(current.copy(tracks = updatedTracks))
        val newSel = EditorSelection(track.id, duplicate.id)
        newSelectionSet.add(newSel)
        lastSelection = newSel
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
        current = current.copy(tracks = updatedTracks)
        val newSel = EditorSelection(target.id, duplicate.id)
        newSelectionSet.add(newSel)
        lastSelection = newSel
      }
    }

    applyProjectState(current, recordUndo = true, forceReload = true)
    if (lastSelection != null) {
      _selection.value = lastSelection
      _multiSelection.value = newSelectionSet
    }
  }

  fun updateSelectedClip(
    recordUndo: Boolean = true,
    forceReload: Boolean = false,
    transform: (TimelineClip) -> TimelineClip,
  ) {
    val targets = if (_multiSelection.value.size > 1) {
      _multiSelection.value
    } else {
      listOfNotNull(_selection.value).toSet()
    }
    if (targets.isEmpty()) return

    val targetIdsByTrack = targets.groupBy({ it.trackId }, { it.clipId })
    val current = _project.value
    val updatedTracks = current.tracks.map { track ->
      val ids = targetIdsByTrack[track.id]?.toSet().orEmpty()
      if (ids.isEmpty()) track
      else track.copy(clips = track.clips.map { clip -> if (clip.id in ids) transform(clip) else clip })
    }
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = recordUndo, forceReload = forceReload)
  }

  fun applyFilterAndAdjustToAllMainClips(includeAdjustments: Boolean) {
    val sourceClip = selectedClip() ?: _project.value.mainTrack?.clips?.firstOrNull() ?: return
    val current = _project.value
    val updatedTracks = current.tracks.map { track ->
      if (track.type != TrackType.MAIN_VIDEO) {
        track
      } else {
        track.copy(
          clips = track.clips.map { c ->
            if (c.kind == ClipKind.VIDEO || c.kind == ClipKind.IMAGE) {
              var next = c.copy(
                filterPreset = sourceClip.filterPreset,
                filterIntensity = sourceClip.filterIntensity,
              )
              if (includeAdjustments) {
                next = next.copy(
                  brightness = sourceClip.brightness,
                  contrast = sourceClip.contrast,
                  saturation = sourceClip.saturation,
                  exposure = sourceClip.exposure,
                  temperature = sourceClip.temperature,
                  highlights = sourceClip.highlights,
                  shadows = sourceClip.shadows,
                  vignetteAmount = sourceClip.vignetteAmount,
                  sharpenAmount = sourceClip.sharpenAmount,
                )
              }
              next
            } else c
          }
        )
      }
    }
    applyProjectState(current.copy(tracks = updatedTracks), recordUndo = true, forceReload = false)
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
    voiceoverMeterJob?.cancel()
    voiceoverRecorder.stopAndDiscard()
    playbackEngine.release()
    exportManager.cancelExport()
    super.onCleared()
  }
}
