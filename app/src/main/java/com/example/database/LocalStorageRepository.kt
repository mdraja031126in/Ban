package com.example.database

import com.example.engine.WorldSettings
import com.example.io.SavedProjectSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository abstracting local Room database access for 3D project metadata and user settings.
 */
class LocalStorageRepository(
  private val projectMetadataDao: ProjectMetadataDao,
  private val userSettingsDao: UserSettingsDao
) {
  val allProjects: Flow<List<ProjectMetadataEntity>> = projectMetadataDao.observeAllProjects()

  val projectSummaries: Flow<List<SavedProjectSummary>> = projectMetadataDao.observeAllProjects()
    .map { entities -> entities.map { it.toSummary() } }

  val userSettings: Flow<WorldSettings?> = userSettingsDao.observeSettings()
    .map { entity -> entity?.toWorldSettings() }

  fun searchProjects(query: String): Flow<List<ProjectMetadataEntity>> =
    projectMetadataDao.searchProjects(query)

  suspend fun getProjectByFileName(fileName: String): ProjectMetadataEntity? =
    projectMetadataDao.getProjectByFileName(fileName)

  suspend fun saveProjectMetadata(
    summary: SavedProjectSummary,
    vfxQualityTier: String = "HIGH"
  ) {
    val existing = projectMetadataDao.getProjectByFileName(summary.fileName)
    val entity = ProjectMetadataEntity(
      fileName = summary.fileName,
      projectName = summary.projectName,
      objectCount = summary.objectCount,
      totalFaces = summary.totalFaces,
      modifiedAt = summary.modifiedAt,
      createdAt = existing?.createdAt ?: summary.modifiedAt,
      thumbnailPath = summary.thumbnailPath ?: existing?.thumbnailPath,
      vfxQualityTier = vfxQualityTier,
      isPinned = existing?.isPinned ?: false
    )
    projectMetadataDao.upsertProject(entity)
  }

  suspend fun syncProjectSummaries(summaries: List<SavedProjectSummary>) {
    if (summaries.isEmpty()) return
    val entities = summaries.map { summary ->
      val existing = projectMetadataDao.getProjectByFileName(summary.fileName)
      ProjectMetadataEntity(
        fileName = summary.fileName,
        projectName = summary.projectName,
        objectCount = summary.objectCount,
        totalFaces = summary.totalFaces,
        modifiedAt = summary.modifiedAt,
        createdAt = existing?.createdAt ?: summary.modifiedAt,
        thumbnailPath = summary.thumbnailPath ?: existing?.thumbnailPath,
        vfxQualityTier = existing?.vfxQualityTier ?: "HIGH",
        isPinned = existing?.isPinned ?: false
      )
    }
    projectMetadataDao.upsertAll(entities)
  }

  suspend fun toggleProjectPinned(fileName: String, pinned: Boolean) {
    projectMetadataDao.setPinned(fileName, pinned)
  }

  suspend fun deleteProjectMetadata(fileName: String) {
    projectMetadataDao.deleteByFileName(fileName)
  }

  suspend fun getSavedSettings(): WorldSettings? =
    userSettingsDao.getSettingsOnce()?.toWorldSettings()

  suspend fun saveSettings(settings: WorldSettings) {
    userSettingsDao.upsertSettings(UserSettingsEntity.fromWorldSettings(settings))
  }

  suspend fun resetSettings() {
    userSettingsDao.clearSettings()
  }
}
