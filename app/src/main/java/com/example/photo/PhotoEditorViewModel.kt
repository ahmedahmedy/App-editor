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

  private val _activeTab = MutableStateFlow(PhotoEditorTab.RETOUCH)
  val activeTab: StateFlow<PhotoEditorTab> = _activeTab.asStateFlow()

  private val _previewImage = MutableStateFlow<ImageBitmap?>(null)
  val previewImage: StateFlow<ImageBitmap?> = _previewImage.asStateFlow()

  private val _originalImage = MutableStateFlow<ImageBitmap?>(null)
  val originalImage: StateFlow<ImageBitmap?> = _originalImage.asStateFlow()

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _isAiProcessing = MutableStateFlow(false)
  val isAiProcessing: StateFlow<Boolean> = _isAiProcessing.asStateFlow()

  private val _isComparingOriginal = MutableStateFlow(false)
  val isComparingOriginal: StateFlow<Boolean> = _isComparingOriginal.asStateFlow()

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

    _activeTab.value = when (initialTabName?.lowercase()) {
      "aibg" -> PhotoEditorTab.AI_BG
      "filters" -> PhotoEditorTab.FILTERS
      "transform" -> PhotoEditorTab.TRANSFORM
      "text" -> PhotoEditorTab.TEXT
      else -> PhotoEditorTab.RETOUCH
    }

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

        if (initialTabName.equals("aibg", ignoreCase = true) && sourceBitmap != null) {
          runAiBgRemoval()
        }
      } finally {
        _isLoading.value = false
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
        val freshState = PhotoEditState()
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
      } finally {
        _isLoading.value = false
      }
    }
  }

  private suspend fun loadBitmapFromUri(uri: Uri) {
    val bmp = processor.loadOrientedBitmap(uri, maxDim = 1440) ?: return
    sourceBitmap?.recycle()
    sourceBitmap = bmp
    _originalImage.value = bmp.asImageBitmap()
    _previewImage.value = bmp.asImageBitmap()
    schedulePreviewRender()
  }

  fun setActiveTab(tab: PhotoEditorTab) {
    _activeTab.value = tab
  }

  fun setComparingOriginal(comparing: Boolean) {
    _isComparingOriginal.value = comparing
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

  fun resetEdits() {
    updateState(recordUndo = true) { PhotoEditState() }
  }

  fun runAiBgRemoval(targetMode: BgReplaceMode = BgReplaceMode.TRANSPARENT) {
    val src = sourceBitmap ?: return
    viewModelScope.launch {
      _isAiProcessing.value = true
      try {
        val mask = foregroundMask ?: processor.extractForegroundMask(src).also {
          foregroundMask = it
        }
        if (mask.isNotEmpty()) {
          updateState(recordUndo = true) {
            it.copy(bgRemoved = true, bgMode = targetMode)
          }
        }
      } finally {
        _isAiProcessing.value = false
      }
    }
  }

  fun selectBgMode(mode: BgReplaceMode) {
    if (mode == BgReplaceMode.KEEP_ORIGINAL) {
      updateState(recordUndo = true) { it.copy(bgRemoved = false, bgMode = mode) }
      return
    }
    if (foregroundMask == null) {
      runAiBgRemoval(mode)
    } else {
      updateState(recordUndo = true) { it.copy(bgRemoved = true, bgMode = mode) }
    }
  }

  fun saveToGallery() {
    val src = sourceBitmap ?: return
    viewModelScope.launch {
      _saveState.value = PhotoSaveState.Saving
      try {
        val state = _editState.value
        val usePng = state.bgRemoved && state.bgMode == BgReplaceMode.TRANSPARENT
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
        val usePng = state.bgRemoved && state.bgMode == BgReplaceMode.TRANSPARENT
        val rendered = processor.renderBitmap(src, foregroundMask, state, includeOverlayText = true)
        val newVideoId = UUID.randomUUID().toString()
        val mediaUri = processor.savePrivateDraftImage(
          projectId = newVideoId,
          bitmap = rendered,
          fileName = "frame_import.${if (usePng) "png" else "jpg"}",
          usePng = usePng,
        )
        rendered.recycle()

        val videoProject = repository.createBlankProject(
          title = "${project.title} Video",
          isPhotoProject = false,
        )
        val clip = TimelineClip(
          kind = ClipKind.IMAGE,
          label = project.title,
          mediaUri = mediaUri,
          sourceDurationMs = 300_000L,
          trimStartMs = 0L,
          trimEndMs = 5_000L,
        )
        val populated = videoProject.copy(
          id = newVideoId,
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
        repository.deleteProject(videoProject.id)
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
      delay(28L)
      val rendered = processor.renderBitmap(src, foregroundMask, _editState.value, includeOverlayText = true)
      _previewImage.value = rendered.asImageBitmap()
    }
  }

  private fun updateUndoFlags() {
    _canUndo.value = undoStack.isNotEmpty()
    _canRedo.value = redoStack.isNotEmpty()
  }

  override fun onCleared() {
    sourceBitmap?.recycle()
    sourceBitmap = null
    super.onCleared()
  }
}
