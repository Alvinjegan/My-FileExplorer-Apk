package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

/**
 * Stores metadata for encrypted files. Plaintext passwords and raw encryption keys are NEVER stored.
 */
@Entity(
  tableName = DatabaseContract.Tables.ENCRYPTION_RECORDS,
  indices = [Index(value = ["encryptedFilePath"], unique = true)],
)
data class EncryptionRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val encryptedFilePath: String,
  val originalFileName: String,
  val originalSizeBytes: Long,
  val algorithm: String,
  val keyMode: String,
  val keyAlias: String? = null,
  val ivBase64: String,
  val saltBase64: String? = null,
  val sha256Checksum: String,
  val encryptedAtEpochMs: Long,
)
