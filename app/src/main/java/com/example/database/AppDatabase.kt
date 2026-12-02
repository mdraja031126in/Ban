package com.example.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
  entities = [
    ProjectMetadataEntity::class,
    UserSettingsEntity::class
  ],
  version = 1,
  exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun projectMetadataDao(): ProjectMetadataDao
  abstract fun userSettingsDao(): UserSettingsDao

  companion object {
    const val DATABASE_NAME = "in3d_studio_local.db"
  }
}
