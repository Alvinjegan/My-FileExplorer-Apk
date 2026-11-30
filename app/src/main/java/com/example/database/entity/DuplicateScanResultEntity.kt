package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(
  tableName = DatabaseContract.Tables.DUPLICATE_SCAN_RESULTS,
  indices = [Index(value = ["scanSessionId", "contentSha256"])],
)
data class DuplicateScanResultEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val scanSessionId: String,
  val contentSha256: String,
  val fileSizeBytes: Long,
  val filePath: String,
  val fileName: String,
  val lastModifiedEpochMs: Long,
  val scannedAtEpochMs: Long,
)
