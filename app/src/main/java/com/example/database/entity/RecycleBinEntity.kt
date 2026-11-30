package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(
  tableName = DatabaseContract.Tables.RECYCLE_BIN,
  indices = [Index(value = ["deletedAtEpochMs"])],
)
data class RecycleBinEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val originalUriOrPath: String,
  val originalName: String,
  val trashFilePath: String,
  val isDirectory: Boolean,
  val mimeType: String,
  val sizeBytes: Long,
  val deletedAtEpochMs: Long,
  val expiresAtEpochMs: Long,
)
