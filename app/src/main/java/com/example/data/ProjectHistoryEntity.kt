package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "project_history")
data class ProjectHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val displayName: String,
  val sourceUri: String,
  val appName: String,
  val packageId: String,
  val projectTypeName: String,
  val fileCount: Int,
  val folderCount: Int,
  val archiveSizeBytes: Long,
  val readinessScore: Int,
  val lastAction: String,
  val analyzedAtMillis: Long,
)
