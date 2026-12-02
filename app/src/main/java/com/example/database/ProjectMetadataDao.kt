package com.example.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectMetadataDao {
  @Query("SELECT * FROM project_metadata ORDER BY isPinned DESC, modifiedAt DESC")
  fun observeAllProjects(): Flow<List<ProjectMetadataEntity>>

  @Query("SELECT * FROM project_metadata WHERE projectName LIKE '%' || :query || '%' ORDER BY isPinned DESC, modifiedAt DESC")
  fun searchProjects(query: String): Flow<List<ProjectMetadataEntity>>

  @Query("SELECT * FROM project_metadata WHERE fileName = :fileName LIMIT 1")
  suspend fun getProjectByFileName(fileName: String): ProjectMetadataEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProject(project: ProjectMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(projects: List<ProjectMetadataEntity>)

  @Update
  suspend fun updateProject(project: ProjectMetadataEntity)

  @Delete
  suspend fun deleteProject(project: ProjectMetadataEntity)

  @Query("DELETE FROM project_metadata WHERE fileName = :fileName")
  suspend fun deleteByFileName(fileName: String)

  @Query("UPDATE project_metadata SET isPinned = :pinned WHERE fileName = :fileName")
  suspend fun setPinned(fileName: String, pinned: Boolean)

  @Query("DELETE FROM project_metadata")
  suspend fun deleteAll()
}
