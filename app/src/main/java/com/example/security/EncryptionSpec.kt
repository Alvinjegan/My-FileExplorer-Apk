package com.example.security

object EncryptionSpec {
  const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
  const val KEY_ALGORITHM = "AES"
  const val KEY_SIZE_BITS = 256
  const val GCM_IV_LENGTH_BYTES = 12
  const val GCM_TAG_LENGTH_BITS = 128
  const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
  const val PBKDF2_ITERATIONS = 120_000
  const val SALT_LENGTH_BYTES = 16
  const val ENCRYPTED_FILE_EXTENSION = ".mfenc"
  const val FORMAT_MAGIC_HEADER = "MFEX1"
}
