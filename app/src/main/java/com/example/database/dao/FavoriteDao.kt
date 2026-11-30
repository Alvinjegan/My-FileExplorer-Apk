package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.FavoriteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
  @Query("SELECT * FROM favorites ORDER BY pinned_order ASC, addedAtEpochMs DESC")
  fun observeAll(): Flow<List<FavoriteEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE uriOrPath = :uriOrPath)")
  fun observeIsFavorite(uriOrPath: String): Flow<Boolean>

  @Query("SELECT * FROM favorites WHERE uriOrPath = :uriOrPath LIMIT 1")
  suspend fun getByKey(uriOrPath: String): FavoriteEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: FavoriteEntity)

  @Query("SELECT * FROM favorites ORDER BY pinned_order ASC, addedAtEpochMs DESC")
  suspend fun getAllOnce(): List<FavoriteEntity>

  @Query("DELETE FROM favorites WHERE uriOrPath = :uriOrPath")
  suspend fun deleteByKey(uriOrPath: String)

  @Query("DELETE FROM favorites")
  suspend fun clearAll()
}
