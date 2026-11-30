package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.FileOperationHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileOperationHistoryDao {
  @Query("SELECT * FROM file_operation_history ORDER BY timestampEpochMs DESC LIMIT :limit")
  fun observeRecent(limit: Int = 100): Flow<List<FileOperationHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: FileOperationHistoryEntity): Long

  @Query("DELETE FROM file_operation_history")
  suspend fun clearAll()
}
