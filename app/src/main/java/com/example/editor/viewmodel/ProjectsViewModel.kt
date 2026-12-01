package com.example.editor.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.data.AppDatabase
import com.example.editor.data.ProjectRepository
import com.example.editor.data.StudioSettings
import com.example.editor.data.StudioSettingsStore
import com.example.editor.media.MediaAssetExtractor
import com.example.editor.model.ClipKind
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.TrackType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProjectsViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = ProjectRepository(
    context = application,
    projectDao = AppDatabase.getInstance(application).projectDao(),
  )
  private val assetExtractor = MediaAssetExtractor(application)
  private val settingsStore = StudioSettingsStore(application)

  val projects: StateFlow<List<TimelineProject>> = repository.observeProjects()
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  private val _settings = MutableStateFlow(settingsStore.load())
  val settings: StateFlow<StudioSettings> = _settings.asStateFlow()

  private val _isPreparingProject = MutableStateFlow(false)
  val isPreparingProject: StateFlow<Boolean> = _isPreparingProject.asStateFlow()

  fun updateSettings(updated: StudioSettings) {
    _settings.value = updated
    settingsStore.save(updated)
  }

  fun createProject(onCreated: (String) -> Unit) {
    viewModelScope.launch {
      val count = projects.value.count { !it.isPhotoProject } + 1
      val created = repository.createBlankProject(title = "Edit #$count", isPhotoProject = false)
      onCreated(created.id)
    }
  }

  fun createProjectWithMedia(uris: List<Uri>, onCreated: (String) -> Unit) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _isPreparingProject.value = true
      try {
        val count = projects.value.count { !it.isPhotoProject } + 1
        val blank = repository.createBlankProject(title = "Edit #$count", isPhotoProject = false)
        var cursor = 0L
        val clips = uris.map { uri ->
          val displayName = repository.resolveDisplayName(uri, "Clip")
          val meta = assetExtractor.inspectAsset(uri, hintIsAudio = false)
          val localUri = repository.persistPickedMediaLocally(
            projectId = blank.id,
            sourceUri = uri,
            fallbackExtension = if (meta.isVideo) "mp4" else "jpg",
          )
          val duration = if (meta.isVideo) meta.durationMs else 5_000L
          val clip = TimelineClip(
            kind = if (meta.isVideo) ClipKind.VIDEO else ClipKind.IMAGE,
            label = displayName.substringBeforeLast('.'),
            mediaUri = localUri,
            sourceDurationMs = if (meta.isVideo) duration else 300_000L,
            timelineStartMs = cursor,
            trimStartMs = 0L,
            trimEndMs = duration,
            sourceHasAudio = meta.isVideo && meta.isAudio,
          )
          cursor += clip.effectiveDurationMs
          clip
        }
        val mainTrack = TimelineTrack(
          id = "main_video_track",
          type = TrackType.MAIN_VIDEO,
          name = "Main",
          clips = clips,
        )
        val populated = blank.copy(
          title = clips.firstOrNull()?.label?.ifBlank { blank.title } ?: blank.title,
          coverUri = clips.firstOrNull()?.mediaUri,
          tracks = listOf(mainTrack),
        )
        repository.saveProject(populated)
        onCreated(populated.id)
      } finally {
        _isPreparingProject.value = false
      }
    }
  }

  fun renameProject(projectId: String, newTitle: String) {
    viewModelScope.launch {
      repository.renameProject(projectId, newTitle)
    }
  }

  fun duplicateProject(projectId: String) {
    viewModelScope.launch {
      repository.duplicateProject(projectId)
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch {
      repository.deleteProject(projectId)
    }
  }
}
