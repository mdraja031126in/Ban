package com.example.database

import android.content.Context
import androidx.room.Room

/**
 * Manual singleton dependency injection provider for the local Room database,
 * its DAOs, and the LocalStorageRepository.
 */
object DatabaseModule {

  @Volatile
  private var databaseInstance: AppDatabase? = null

  @Volatile
  private var repositoryInstance: LocalStorageRepository? = null

  fun provideDatabase(context: Context): AppDatabase {
    return databaseInstance ?: synchronized(this) {
      databaseInstance ?: Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        AppDatabase.DATABASE_NAME
      )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
        .also { databaseInstance = it }
    }
  }

  fun provideProjectMetadataDao(database: AppDatabase): ProjectMetadataDao =
    database.projectMetadataDao()

  fun provideUserSettingsDao(database: AppDatabase): UserSettingsDao =
    database.userSettingsDao()

  fun provideLocalStorageRepository(context: Context): LocalStorageRepository {
    return repositoryInstance ?: synchronized(this) {
      repositoryInstance ?: run {
        val db = provideDatabase(context)
        LocalStorageRepository(
          projectMetadataDao = provideProjectMetadataDao(db),
          userSettingsDao = provideUserSettingsDao(db)
        ).also { repositoryInstance = it }
      }
    }
  }

  /**
   * Allows tests to inject an in-memory Room database instance cleanly.
   */
  fun setTestInstances(database: AppDatabase?) {
    synchronized(this) {
      databaseInstance = database
      repositoryInstance = database?.let {
        LocalStorageRepository(
          projectMetadataDao = it.projectMetadataDao(),
          userSettingsDao = it.userSettingsDao()
        )
      }
    }
  }
}
