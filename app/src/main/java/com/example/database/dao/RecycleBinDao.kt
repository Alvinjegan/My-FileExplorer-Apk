package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.RecycleBinEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecycleBinDao {
  @Query("SELECT * FROM recycle_bin ORDER BY deletedAtEpochMs DESC")
  fun observeAll(): Flow<List<RecycleBinEntity>>

  @Query("SELECT * FROM recycle_bin WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): RecycleBinEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: RecycleBinEntity): Long

  @Query("DELETE FROM recycle_bin WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM recycle_bin WHERE expiresAtEpochMs <= :nowEpochMs")
  suspend fun deleteExpired(nowEpochMs: Long)

  @Query("DELETE FROM recycle_bin")
  suspend fun clearAll()
}
