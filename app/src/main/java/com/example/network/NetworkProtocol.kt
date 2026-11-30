package com.example.network

enum class NetworkProtocol(
  val displayName: String,
  val defaultPort: Int,
  val isEncryptedByDefault: Boolean,
) {
  SMB(displayName = "SMB2 / SMB3", defaultPort = 445, isEncryptedByDefault = true),
  SFTP(displayName = "SFTP (SSH)", defaultPort = 22, isEncryptedByDefault = true),
  FTPS(displayName = "FTPS (TLS)", defaultPort = 990, isEncryptedByDefault = true),
  FTP(displayName = "FTP (Unencrypted)", defaultPort = 21, isEncryptedByDefault = false),
}
