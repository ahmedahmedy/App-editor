package com.example.editor.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.editor.model.TimelineProject
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProjectRepository(
  private val context: Context,
  private val projectDao: ProjectDao,
) {
  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val projectAdapter = moshi.adapter(TimelineProject::class.java)

  fun observeProjects(): Flow<List<TimelineProject>> =
    projectDao.observeAllProjects().map { entities ->
      entities.mapNotNull { entity ->
        runCatching { projectAdapter.fromJson(entity.projectJson) }.getOrNull()
      }
    }

  suspend fun getProject(projectId: String): TimelineProject? = withContext(Dispatchers.IO) {
    val entity = projectDao.getProjectById(projectId) ?: return@withContext null
    runCatching { projectAdapter.fromJson(entity.projectJson) }.getOrNull()
  }

  suspend fun saveProject(project: TimelineProject) = withContext(Dispatchers.IO) {
    val updated = project.copy(updatedAtMs = System.currentTimeMillis())
    val firstVisualClip = updated.tracks
      .flatMap { it.clips }
      .firstOrNull { !it.mediaUri.isNullOrBlank() && (it.kind.name == "VIDEO" || it.kind.name == "IMAGE") }
    val thumb = updated.coverUri ?: firstVisualClip?.mediaUri
    val json = projectAdapter.toJson(updated)
    projectDao.upsertProject(
      ProjectEntity(
        id = updated.id,
        title = updated.title,
        updatedAtMs = updated.updatedAtMs,
        durationMs = updated.totalDurationMs,
        thumbnailUri = thumb,
        projectJson = json,
      )
    )
  }

  suspend fun createBlankProject(
    title: String = "Untitled Edit",
    isPhotoProject: Boolean = false,
  ): TimelineProject {
    val settings = StudioSettingsStore(context).load()
    val project = TimelineProject(
      id = UUID.randomUUID().toString(),
      title = title,
      isPhotoProject = isPhotoProject,
      aspectRatio = settings.defaultRatio,
      resolution = settings.defaultResolution,
      fps = settings.defaultFps,
    )
    saveProject(project)
    return project
  }

  suspend fun renameProject(projectId: String, newTitle: String) {
    if (newTitle.isBlank()) return
    val existing = getProject(projectId) ?: return
    saveProject(existing.copy(title = newTitle.trim()))
  }

  suspend fun duplicateProject(projectId: String): TimelineProject? {
    val existing = getProject(projectId) ?: return null
    val copy = existing.copy(
      id = UUID.randomUUID().toString(),
      title = "${existing.title} Copy",
      createdAtMs = System.currentTimeMillis(),
      updatedAtMs = System.currentTimeMillis(),
    )
    saveProject(copy)
    return copy
  }

  suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
    projectDao.deleteProjectById(projectId)
    File(context.filesDir, "project_media/$projectId").deleteRecursively()
  }

  /**
   * Copies picked content:// media into app-private storage so drafts remain playable
   * after app restarts even when system Photo Picker temporary URI grants expire.
   */
  suspend fun persistPickedMediaLocally(
    projectId: String,
    sourceUri: Uri,
    fallbackExtension: String,
  ): String = withContext(Dispatchers.IO) {
    if (sourceUri.scheme == "file") return@withContext sourceUri.toString()
    val mediaDir = File(context.filesDir, "project_media/$projectId").apply { mkdirs() }
    val mimeType = context.contentResolver.getType(sourceUri).orEmpty()
    val ext = when {
      mimeType.contains("mp4") -> "mp4"
      mimeType.contains("webm") -> "webm"
      mimeType.contains("quicktime") -> "mov"
      mimeType.contains("png") -> "png"
      mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
      mimeType.contains("webp") -> "webp"
      mimeType.contains("mpeg") -> "mp3"
      mimeType.contains("mp4a") || mimeType.contains("aac") -> "m4a"
      mimeType.contains("wav") -> "wav"
      mimeType.contains("ogg") -> "ogg"
      else -> fallbackExtension
    }
    val destFile = File(mediaDir, "${UUID.randomUUID()}.$ext")
    runCatching {
      context.contentResolver.openInputStream(sourceUri)?.use { input ->
        destFile.outputStream().use { output ->
          input.copyTo(output, bufferSize = 64 * 1024)
        }
      }
      if (destFile.exists() && destFile.length() > 0L) {
        Uri.fromFile(destFile).toString()
      } else {
        sourceUri.toString()
      }
    }.getOrElse { sourceUri.toString() }
  }

  fun resolveDisplayName(uri: Uri, fallback: String): String {
    if (uri.scheme == "file") return uri.lastPathSegment ?: fallback
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
  }
}
