package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.NetworkConnectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NetworkConnectionDao {
  @Query("SELECT * FROM network_connections ORDER BY name ASC")
  fun observeAll(): Flow<List<NetworkConnectionEntity>>

  @Query("SELECT * FROM network_connections WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): NetworkConnectionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: NetworkConnectionEntity): Long

  @Query("DELETE FROM network_connections WHERE id = :id")
  suspend fun deleteById(id: Long)
}
