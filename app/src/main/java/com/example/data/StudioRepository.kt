package com.example.data

import com.example.model.AnalyzedProject
import kotlinx.coroutines.flow.Flow

class StudioRepository(private val historyDao: ProjectHistoryDao) {

  val history: Flow<List<ProjectHistoryEntity>> = historyDao.observeAll()

  suspend fun saveAnalyzedProject(project: AnalyzedProject) {
    historyDao.insert(
      ProjectHistoryEntity(
        displayName = project.displayName,
        sourceUri = project.sourceUri,
        appName = project.metadata.appName.ifBlank { project.displayName.removeSuffix(".zip") },
        packageId = project.metadata.packageId.ifBlank { "N/A" },
        projectTypeName = project.projectType.name,
        fileCount = project.fileCount,
        folderCount = project.folderCount,
        archiveSizeBytes = project.archiveSizeBytes,
        readinessScore = project.readinessScore,
        lastAction = "Scanned",
        analyzedAtMillis = project.analyzedAtMillis,
      )
    )
  }

  suspend fun markExportAction(sourceUri: String, actionLabel: String) {
    historyDao.updateLastActionByUri(
      sourceUri = sourceUri,
      action = actionLabel,
      timestamp = System.currentTimeMillis(),
    )
  }

  suspend fun deleteById(id: Long) = historyDao.deleteById(id)

  suspend fun clearAll() = historyDao.clearAll()
}
