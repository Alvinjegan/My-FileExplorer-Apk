package com.example.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
  /**
   * Migration from v1 to v2:
   * - Adds `pinned_order` column to `favorites` with default 0 for manual favorite ordering.
   * - Ensures index `index_recent_files_lastAccessedEpochMs` exists on `recent_files`.
   */
  val MIGRATION_1_2 =
    object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "ALTER TABLE `${DatabaseContract.Tables.FAVORITES}` ADD COLUMN `pinned_order` INTEGER NOT NULL DEFAULT 0"
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS `index_recent_files_lastAccessedEpochMs` ON `${DatabaseContract.Tables.RECENT_FILES}` (`lastAccessedEpochMs`)"
        )
      }
    }

  /**
   * Migration from v2 to v3:
   * - Adds `view_mode` column to `app_settings` with default `'LIST'` to persist List/Grid view preference.
   */
  val MIGRATION_2_3 =
    object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "ALTER TABLE `${DatabaseContract.Tables.APP_SETTINGS}` ADD COLUMN `view_mode` TEXT NOT NULL DEFAULT 'LIST'"
        )
      }
    }

  val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
