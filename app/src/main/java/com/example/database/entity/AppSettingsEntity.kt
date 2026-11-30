package com.example.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(tableName = DatabaseContract.Tables.APP_SETTINGS)
data class AppSettingsEntity(
  @PrimaryKey val id: Int = SINGLETON_ID,
  val themeMode: String = "SYSTEM",
  val showHiddenFiles: Boolean = false,
  val defaultSortOption: String = "NAME_ASC",
  @ColumnInfo(name = "view_mode", defaultValue = "LIST") val viewMode: String = "LIST",
  val confirmBeforeDelete: Boolean = true,
  val moveToRecycleBinByDefault: Boolean = true,
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
) {
  companion object {
    const val SINGLETON_ID = 1
  }
}
