package com.example.photo

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.data.AppDatabase
import com.example.editor.data.ProjectRepository
import com.example.editor.model.ClipKind
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.TrackType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = ProjectRepository(
    context = application,
    projectDao = AppDatabase.getInstance(application).projectDao(),
  )
  private val processor = PhotoProcessor(application)

  private var sourceBitmap: Bitmap? = null
  private var foregroundMask: ByteArray? = null
  private var project: TimelineProject = TimelineProject(isPhotoProject = true)

  private val _projectTitle = MutableStateFlow("Photo Edit")
  val projectTitle: StateFlow<String> = _projectTitle.asStateFlow()

  private val _editState = MutableStateFlow(PhotoEditState())
  val editState: StateFlow<PhotoEditState> = _editState.asStateFlow()

  private val _activeTab = MutableStateFlow<PhotoEditorTab?>(null)
  val activeTab: StateFlow<PhotoEditorTab?> = _activeTab.asStateFlow()

  private val _previewImage = MutableStateFlow<ImageBitmap?>(null)
  val previewImage: StateFlow<ImageBitmap?> = _previewImage.asStateFlow()

  private val _originalImage = MutableStateFlow<ImageBitmap?>(null)
  val originalImage: StateFlow<ImageBitmap?> = _originalImage.asStateFlow()

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _isAiProcessing = MutableStateFlow(false)
  val isAiProcessing: StateFlow<Boolean> = _isAiProcessing.asStateFlow()

  private val _saveState = MutableStateFlow<PhotoSaveState>(PhotoSaveState.Idle)
  val saveState: StateFlow<PhotoSaveState> = _saveState.asStateFlow()

  private val undoStack = ArrayDeque<PhotoEditState>()
  private val redoStack = ArrayDeque<PhotoEditState>()

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private var renderJob: Job? = null
  private var initializedKey: String? = null

  fun initialize(
    projectId: String,
    initialUriString: String?,
    initialTabName: String?,
  ) {
    val key = "$projectId|${initialUriString.orEmpty()}|${initialTabName.orEmpty()}"
    if (initializedKey == key) return
    initializedKey = key

    viewModelScope.launch {
      _isLoading.value = true
      try {
        val loadedProject = if (projectId.isNotBlank() && projectId != "new") {
          repository.getProject(projectId)
        } else null

        if (loadedProject != null) {
          project = loadedProject.copy(isPhotoProject = true)
          _projectTitle.value = project.title
          val existingUri = project.coverUri
            ?: project.mainTrack?.clips?.firstOrNull()?.mediaUri
          if (!existingUri.isNullOrBlank()) {
            loadBitmapFromUri(Uri.parse(existingUri))
          }
        } else if (!initialUriString.isNullOrBlank()) {
          val pickedUri = Uri.parse(initialUriString)
          val displayName = repository.resolveDisplayName(pickedUri, "Photo Edit")
            .substringBeforeLast('.')
            .ifBlank { "Photo Edit" }
          val newId = UUID.randomUUID().toString()
          val localUri = repository.persistPickedMediaLocally(newId, pickedUri, "jpg")
          val clip = TimelineClip(
            kind = ClipKind.IMAGE,
            label = displayName,
            mediaUri = localUri,
            sourceDurationMs = 300_000L,
            trimStartMs = 0L,
            trimEndMs = 5_000L,
          )
          project = TimelineProject(
            id = newId,
            title = displayName,
            isPhotoProject = true,
            coverUri = localUri,
            tracks = listOf(
              TimelineTrack(
                id = "main_video_track",
                type = TrackType.MAIN_VIDEO,
                name = "Photo",
                clips = listOf(clip),
              )
            ),
          )
          _projectTitle.value = project.title
          repository.saveProject(project)
          loadBitmapFromUri(Uri.parse(localUri))
        }

        val src = sourceBitmap
        if (src != null) {
          // Prepare segmentation mask up-front so Background Blur, Background Enhancer, and Face Retouch work instantaneously
          ensureMaskLoaded(src)
          when (initialTabName?.lowercase()) {
            "aibg" -> {
              _activeTab.value = PhotoEditorTab.BG_ENHANCER
              _editState.value = PhotoEditState(
                bgEnhancerEnabled = true,
                bgMode = BgReplaceMode.TRANSPARENT,
              )
            }
            "filters" -> {
              _activeTab.value = PhotoEditorTab.COLORS
              _editState.value = PhotoEditState(
                colorsEnabled = true,
                filterPreset = PhotoFilterPreset.VIVID,
              )
            }
            "retouch" -> {
              _activeTab.value = PhotoEditorTab.FACE_RETOUCH
              _editState.value = PhotoEditState(
                faceRetouchEnabled = true,
                enhanceEnabled = true,
              )
            }
            else -> {
              // Full Result studio mode matching the reference UI
              _activeTab.value = null
              _editState.value = PhotoEditState(
                bgBlurEnabled = true,
                bgEnhancerEnabled = true,
                faceRetouchEnabled = true,
                enhanceEnabled = true,
              )
            }
          }
          schedulePreviewRender()
        }
      } finally {
        _isLoading.value = false
      }
    }
  }

  private suspend fun ensureMaskLoaded(src: Bitmap) {
    if (foregroundMask != null) return
    _isAiProcessing.value = true
    try {
      foregroundMask = processor.extractForegroundMask(src)
    } finally {
      _isAiProcessing.value = false
    }
  }

  fun onToolSelected(tab: PhotoEditorTab) {
    val currentOpen = _activeTab.value
    if (currentOpen == tab) {
      // Collapse adjustment tray if tapping already-open tool
      _activeTab.value = null
      return
    }
    _activeTab.value = tab

    // Auto-enable the chosen enhancement if it wasn't active yet so user sees immediate live result
    val cur = _editState.value
    val updated = when (tab) {
      PhotoEditorTab.BG_BLUR -> if (!cur.bgBlurEnabled) cur.copy(bgBlurEnabled = true) else cur
      PhotoEditorTab.COLORS -> if (!cur.colorsEnabled) cur.copy(colorsEnabled = true) else cur
      PhotoEditorTab.BG_ENHANCER -> if (!cur.bgEnhancerEnabled) cur.copy(bgEnhancerEnabled = true) else cur
      PhotoEditorTab.FACE_RETOUCH -> if (!cur.faceRetouchEnabled) cur.copy(faceRetouchEnabled = true) else cur
      PhotoEditorTab.ENHANCE -> if (!cur.enhanceEnabled) cur.copy(enhanceEnabled = true) else cur
      PhotoEditorTab.TRANSFORM, PhotoEditorTab.TEXT -> cur
    }
    if (updated != cur) {
      updateState(recordUndo = true) { updated }
    }
  }

  fun closeToolTray() {
    _activeTab.value = null
  }

  fun toggleToolEnabled(tab: PhotoEditorTab) {
    val src = sourceBitmap
    viewModelScope.launch {
      if (src != null && (tab == PhotoEditorTab.BG_BLUR || tab == PhotoEditorTab.BG_ENHANCER || tab == PhotoEditorTab.FACE_RETOUCH)) {
        ensureMaskLoaded(src)
      }
      updateState(recordUndo = true) { cur ->
        when (tab) {
          PhotoEditorTab.BG_BLUR -> cur.copy(bgBlurEnabled = !cur.bgBlurEnabled)
          PhotoEditorTab.COLORS -> cur.copy(colorsEnabled = !cur.colorsEnabled)
          PhotoEditorTab.BG_ENHANCER -> cur.copy(bgEnhancerEnabled = !cur.bgEnhancerEnabled)
          PhotoEditorTab.FACE_RETOUCH -> cur.copy(faceRetouchEnabled = !cur.faceRetouchEnabled)
          PhotoEditorTab.ENHANCE -> cur.copy(enhanceEnabled = !cur.enhanceEnabled)
          else -> cur
        }
      }
    }
  }

  fun replacePhoto(uri: Uri) {
    viewModelScope.launch {
      _isLoading.value = true
      try {
        val localUri = repository.persistPickedMediaLocally(project.id, uri, "jpg")
        val name = repository.resolveDisplayName(uri, "Photo Edit").substringBeforeLast('.')
        foregroundMask = null
        val freshState = PhotoEditState(
          bgBlurEnabled = true,
          bgEnhancerEnabled = true,
          faceRetouchEnabled = true,
          enhanceEnabled = true,
        )
        undoStack.clear()
        redoStack.clear()
        updateUndoFlags()
        _editState.value = freshState

        val clip = TimelineClip(
          kind = ClipKind.IMAGE,
          label = name,
          mediaUri = localUri,
          sourceDurationMs = 300_000L,
          trimStartMs = 0L,
          trimEndMs = 5_000L,
        )
        project = project.copy(
          title = name.ifBlank { project.title },
          isPhotoProject = true,
          coverUri = localUri,
          tracks = listOf(
            TimelineTrack(
              id = "main_video_track",
              type = TrackType.MAIN_VIDEO,
              name = "Photo",
              clips = listOf(clip),
            )
          ),
        )
        _projectTitle.value = project.title
        repository.saveProject(project)
        loadBitmapFromUri(Uri.parse(localUri))
        sourceBitmap?.let { ensureMaskLoaded(it) }
        schedulePreviewRender()
      } finally {
        _isLoading.value = false
      }
    }
  }

  private suspend fun loadBitmapFromUri(uri: Uri) {
    val bmp = processor.loadOrientedBitmap(uri, maxDim = 1440) ?: return
    renderJob?.cancel()
    renderJob = null
    sourceBitmap?.recycle()
    sourceBitmap = bmp
    _originalImage.value = bmp.asImageBitmap()
    _previewImage.value = bmp.asImageBitmap()
  }

  fun updateState(recordUndo: Boolean = true, transform: (PhotoEditState) -> PhotoEditState) {
    val prev = _editState.value
    val next = transform(prev)
    if (next == prev) return
    if (recordUndo) {
      undoStack.addLast(prev)
      while (undoStack.size > 30) undoStack.removeFirst()
      redoStack.clear()
      updateUndoFlags()
    }
    _editState.value = next
    schedulePreviewRender()
  }

  fun undo() {
    if (undoStack.isEmpty()) return
    redoStack.addLast(_editState.value)
    _editState.value = undoStack.removeLast()
    updateUndoFlags()
    schedulePreviewRender()
  }

  fun redo() {
    if (redoStack.isEmpty()) return
    undoStack.addLast(_editState.value)
    _editState.value = redoStack.removeLast()
    updateUndoFlags()
    schedulePreviewRender()
  }

  fun resetAllEdits() {
    updateState(recordUndo = true) { PhotoEditState() }
  }

  fun runAiCutout(targetMode: BgReplaceMode = BgReplaceMode.TRANSPARENT) {
    val src = sourceBitmap ?: return
    viewModelScope.launch {
      ensureMaskLoaded(src)
      updateState(recordUndo = true) {
        it.copy(bgEnhancerEnabled = true, bgMode = targetMode)
      }
    }
  }

  fun saveToGallery() {
    val src = sourceBitmap ?: return
    viewModelScope.launch {
      _saveState.value = PhotoSaveState.Saving
      try {
        val state = _editState.value
        val usePng = state.isTransparentCutout
        val rendered = processor.renderBitmap(src, foregroundMask, state, includeOverlayText = true)
        val saved = processor.savePhotoToGallery(rendered, usePng = usePng)
        val draftUri = processor.savePrivateDraftImage(
          projectId = project.id,
          bitmap = rendered,
          fileName = "photo_cover.${if (usePng) "png" else "jpg"}",
          usePng = usePng,
        )
        rendered.recycle()

        if (saved != null) {
          val updated = project.copy(
            isPhotoProject = true,
            coverUri = draftUri,
          )
          project = updated
          repository.saveProject(updated)
          _saveState.value = PhotoSaveState.Saved(saved.first, saved.second)
        } else {
          _saveState.value = PhotoSaveState.Error("Failed to save image to Pictures/CutFrame.")
        }
      } catch (t: Throwable) {
        _saveState.value = PhotoSaveState.Error(t.localizedMessage ?: "Photo export failed.")
      }
    }
  }

  fun dismissSaveState() {
    _saveState.value = PhotoSaveState.Idle
  }

  fun sendToVideoEditor(onReady: (String) -> Unit) {
    val src = sourceBitmap ?: return
    viewModelScope.launch {
      _isLoading.value = true
      try {
        val state = _editState.value
        val usePng = state.isTransparentCutout
        val rendered = processor.renderBitmap(src, foregroundMask, state, includeOverlayText = true)
        val newVideoId = UUID.randomUUID().toString()
        val mediaUri = processor.savePrivateDraftImage(
          projectId = newVideoId,
          bitmap = rendered,
          fileName = "frame_import.${if (usePng) "png" else "jpg"}",
          usePng = usePng,
        )
        rendered.recycle()

        val settings = com.example.editor.data.StudioSettingsStore(getApplication()).load()
        val clip = TimelineClip(
          kind = ClipKind.IMAGE,
          label = project.title,
          mediaUri = mediaUri,
          sourceDurationMs = 300_000L,
          trimStartMs = 0L,
          trimEndMs = 5_000L,
          sourceHasAudio = false,
        )
        val populated = TimelineProject(
          id = newVideoId,
          title = "${project.title} Video",
          isPhotoProject = false,
          aspectRatio = settings.defaultRatio,
          resolution = settings.defaultResolution,
          fps = settings.defaultFps,
          coverUri = mediaUri,
          tracks = listOf(
            TimelineTrack(
              id = "main_video_track",
              type = TrackType.MAIN_VIDEO,
              name = "Main",
              clips = listOf(clip),
            )
          ),
        )
        repository.saveProject(populated)
        onReady(populated.id)
      } finally {
        _isLoading.value = false
      }
    }
  }

  private fun schedulePreviewRender() {
    val src = sourceBitmap ?: return
    renderJob?.cancel()
    renderJob = viewModelScope.launch {
      delay(25L)
      val rendered = processor.renderBitmap(src, foregroundMask, _editState.value, includeOverlayText = true)
      _previewImage.value = rendered.asImageBitmap()
    }
  }

  private fun updateUndoFlags() {
    _canUndo.value = undoStack.isNotEmpty()
    _canRedo.value = redoStack.isNotEmpty()
  }

  override fun onCleared() {
    renderJob?.cancel()
    sourceBitmap?.recycle()
    sourceBitmap = null
    super.onCleared()
  }
}
