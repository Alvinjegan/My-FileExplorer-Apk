package com.example.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.database.dao.AppSettingsDao
import com.example.database.dao.DuplicateScanResultDao
import com.example.database.dao.EncryptionRecordDao
import com.example.database.dao.FavoriteDao
import com.example.database.dao.FileOperationHistoryDao
import com.example.database.dao.NetworkConnectionDao
import com.example.database.dao.RecentFileDao
import com.example.database.dao.RecycleBinDao
import com.example.database.dao.SearchHistoryDao
import com.example.database.entity.AppSettingsEntity
import com.example.database.entity.DuplicateScanResultEntity
import com.example.database.entity.EncryptionRecordEntity
import com.example.database.entity.FavoriteEntity
import com.example.database.entity.FileOperationHistoryEntity
import com.example.database.entity.NetworkConnectionEntity
import com.example.database.entity.RecentFileEntity
import com.example.database.entity.RecycleBinEntity
import com.example.database.entity.SearchHistoryEntity

@Database(
  entities =
    [
      FavoriteEntity::class,
      RecentFileEntity::class,
      SearchHistoryEntity::class,
      AppSettingsEntity::class,
      RecycleBinEntity::class,
      NetworkConnectionEntity::class,
      EncryptionRecordEntity::class,
      DuplicateScanResultEntity::class,
      FileOperationHistoryEntity::class,
    ],
  version = DatabaseContract.CURRENT_SCHEMA_VERSION,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun favoriteDao(): FavoriteDao

  abstract fun recentFileDao(): RecentFileDao

  abstract fun searchHistoryDao(): SearchHistoryDao

  abstract fun appSettingsDao(): AppSettingsDao

  abstract fun recycleBinDao(): RecycleBinDao

  abstract fun networkConnectionDao(): NetworkConnectionDao

  abstract fun encryptionRecordDao(): EncryptionRecordDao

  abstract fun duplicateScanResultDao(): DuplicateScanResultDao

  abstract fun fileOperationHistoryDao(): FileOperationHistoryDao
}
