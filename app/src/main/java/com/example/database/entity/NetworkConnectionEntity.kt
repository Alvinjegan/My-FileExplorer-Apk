package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

/**
 * Stores saved network storage profiles.
 * Passwords or private passphrases are NEVER stored in plaintext; only Keystore-encrypted
 * ciphertext blobs and their associated IV / Keystore alias references are persisted.
 */
@Entity(tableName = DatabaseContract.Tables.NETWORK_CONNECTIONS)
data class NetworkConnectionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val protocol: String,
  val host: String,
  val port: Int,
  val shareOrBasePath: String,
  val username: String,
  val encryptedCredentialBlob: String? = null,
  val credentialIv: String? = null,
  val keystoreAlias: String? = null,
  val allowUnencryptedWarningAck: Boolean = false,
  val lastConnectedEpochMs: Long? = null,
  val createdAtEpochMs: Long,
)
