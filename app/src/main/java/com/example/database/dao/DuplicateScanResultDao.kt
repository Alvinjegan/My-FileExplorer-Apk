package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.DuplicateScanResultEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DuplicateScanResultDao {
  @Query(
    "SELECT * FROM duplicate_scan_results WHERE scanSessionId = :sessionId ORDER BY fileSizeBytes DESC, contentSha256 ASC"
  )
  fun observeBySession(sessionId: String): Flow<List<DuplicateScanResultEntity>>

  @Query(
    "SELECT * FROM duplicate_scan_results ORDER BY scannedAtEpochMs DESC, fileSizeBytes DESC"
  )
  fun observeAll(): Flow<List<DuplicateScanResultEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(results: List<DuplicateScanResultEntity>)

  @Query("DELETE FROM duplicate_scan_results WHERE scanSessionId = :sessionId")
  suspend fun clearSession(sessionId: String)

  @Query("DELETE FROM duplicate_scan_results")
  suspend fun clearAll()
}
