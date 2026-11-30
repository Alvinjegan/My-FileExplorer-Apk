package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(
  tableName = DatabaseContract.Tables.FILE_OPERATION_HISTORY,
  indices = [Index(value = ["timestampEpochMs"])],
)
data class FileOperationHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val operationType: String,
  val sourcePathOrUri: String,
  val targetPathOrUri: String? = null,
  val status: String,
  val itemCount: Int,
  val totalBytes: Long,
  val errorMessage: String? = null,
  val timestampEpochMs: Long,
)
