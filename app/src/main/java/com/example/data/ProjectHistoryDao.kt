package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectHistoryDao {

  @Query("SELECT * FROM project_history ORDER BY analyzedAtMillis DESC LIMIT 50")
  fun observeAll(): Flow<List<ProjectHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: ProjectHistoryEntity): Long

  @Query("UPDATE project_history SET lastAction = :action, analyzedAtMillis = :timestamp WHERE sourceUri = :sourceUri")
  suspend fun updateLastActionByUri(sourceUri: String, action: String, timestamp: Long)

  @Query("DELETE FROM project_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM project_history")
  suspend fun clearAll()
}
