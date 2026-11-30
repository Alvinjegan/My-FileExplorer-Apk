package com.example.database

object DatabaseContract {
  const val DATABASE_NAME = "myfile_explorer.db"
  const val INITIAL_SCHEMA_VERSION = 1
  const val CURRENT_SCHEMA_VERSION = 3

  object Tables {
    const val FAVORITES = "favorites"
    const val RECENT_FILES = "recent_files"
    const val SEARCH_HISTORY = "search_history"
    const val APP_SETTINGS = "app_settings"
    const val RECYCLE_BIN = "recycle_bin"
    const val NETWORK_CONNECTIONS = "network_connections"
    const val ENCRYPTION_RECORDS = "encryption_records"
    const val DUPLICATE_SCAN_RESULTS = "duplicate_scan_results"
    const val FILE_OPERATION_HISTORY = "file_operation_history"
  }
}
