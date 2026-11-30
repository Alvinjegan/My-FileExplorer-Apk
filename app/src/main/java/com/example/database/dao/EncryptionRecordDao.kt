package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.EncryptionRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EncryptionRecordDao {
  @Query("SELECT * FROM encryption_records ORDER BY encryptedAtEpochMs DESC")
  fun observeAll(): Flow<List<EncryptionRecordEntity>>

  @Query("SELECT * FROM encryption_records WHERE encryptedFilePath = :encryptedFilePath LIMIT 1")
  suspend fun getByEncryptedPath(encryptedFilePath: String): EncryptionRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: EncryptionRecordEntity): Long

  @Query("DELETE FROM encryption_records WHERE id = :id")
  suspend fun deleteById(id: Long)
}
