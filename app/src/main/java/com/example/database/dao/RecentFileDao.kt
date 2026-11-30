package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.RecentFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentFileDao {
  @Query("SELECT * FROM recent_files ORDER BY lastAccessedEpochMs DESC LIMIT :limit")
  fun observeRecent(limit: Int = 100): Flow<List<RecentFileEntity>>

  @Query("SELECT * FROM recent_files WHERE uriOrPath = :uriOrPath LIMIT 1")
  suspend fun getByKey(uriOrPath: String): RecentFileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: RecentFileEntity)

  @Query("SELECT * FROM recent_files ORDER BY lastAccessedEpochMs DESC")
  suspend fun getAllOnce(): List<RecentFileEntity>

  @Query("DELETE FROM recent_files WHERE uriOrPath = :uriOrPath")
  suspend fun deleteByKey(uriOrPath: String)

  @Query("DELETE FROM recent_files")
  suspend fun clearAll()
}
