package com.example.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(tableName = DatabaseContract.Tables.FAVORITES)
data class FavoriteEntity(
  @PrimaryKey val uriOrPath: String,
  val displayName: String,
  val path: String?,
  val isDirectory: Boolean,
  val mimeType: String,
  val sizeBytes: Long,
  val addedAtEpochMs: Long,
  @ColumnInfo(name = "pinned_order", defaultValue = "0") val pinnedOrder: Int = 0,
)
