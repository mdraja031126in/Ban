package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserSettingsDao {
  @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
  fun observeSettings(): Flow<UserSettingsEntity?>

  @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
  suspend fun getSettingsOnce(): UserSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSettings(settings: UserSettingsEntity)

  @Update
  suspend fun updateSettings(settings: UserSettingsEntity)

  @Query("DELETE FROM user_settings")
  suspend fun clearSettings()
}
