package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(
  tableName = DatabaseContract.Tables.RECENT_FILES,
  indices = [Index(value = ["lastAccessedEpochMs"])],
)
data class RecentFileEntity(
  @PrimaryKey val uriOrPath: String,
  val displayName: String,
  val path: String?,
  val mimeType: String,
  val category: String,
  val sizeBytes: Long,
  val lastAccessedEpochMs: Long,
  val accessCount: Int = 1,
)
