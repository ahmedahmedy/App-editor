package com.example.editor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
  @PrimaryKey val id: String,
  val title: String,
  val updatedAtMs: Long,
  val durationMs: Long,
  val thumbnailUri: String?,
  val projectJson: String,
)
