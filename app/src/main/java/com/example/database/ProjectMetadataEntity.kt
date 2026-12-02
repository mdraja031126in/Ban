package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.io.SavedProjectSummary

@Entity(tableName = "project_metadata")
data class ProjectMetadataEntity(
  @PrimaryKey
  val fileName: String,
  val projectName: String,
  val objectCount: Int,
  val totalFaces: Int,
  val modifiedAt: Long,
  val createdAt: Long = modifiedAt,
  val thumbnailPath: String? = null,
  val vfxQualityTier: String = "HIGH",
  val isPinned: Boolean = false
) {
  fun toSummary(): SavedProjectSummary = SavedProjectSummary(
    fileName = fileName,
    projectName = projectName,
    objectCount = objectCount,
    totalFaces = totalFaces,
    modifiedAt = modifiedAt,
    thumbnailPath = thumbnailPath
  )

  companion object {
    fun fromSummary(
      summary: SavedProjectSummary,
      vfxQualityTier: String = "HIGH",
      isPinned: Boolean = false
    ): ProjectMetadataEntity = ProjectMetadataEntity(
      fileName = summary.fileName,
      projectName = summary.projectName,
      objectCount = summary.objectCount,
      totalFaces = summary.totalFaces,
      modifiedAt = summary.modifiedAt,
      createdAt = summary.modifiedAt,
      thumbnailPath = summary.thumbnailPath,
      vfxQualityTier = vfxQualityTier,
      isPinned = isPinned
    )
  }
}
