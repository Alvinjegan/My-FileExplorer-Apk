package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.database.AppDatabase
import com.example.database.DatabaseContract
import com.example.database.DatabaseMigrations
import com.example.database.dao.AppSettingsDao
import com.example.database.dao.DuplicateScanResultDao
import com.example.database.dao.EncryptionRecordDao
import com.example.database.dao.FavoriteDao
import com.example.database.dao.FileOperationHistoryDao
import com.example.database.dao.NetworkConnectionDao
import com.example.database.dao.RecentFileDao
import com.example.database.dao.RecycleBinDao
import com.example.database.dao.SearchHistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

  @Provides
  @Singleton
  fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
    Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        DatabaseContract.DATABASE_NAME,
      )
      .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
      .build()

  @Provides fun provideFavoriteDao(db: AppDatabase): FavoriteDao = db.favoriteDao()

  @Provides fun provideRecentFileDao(db: AppDatabase): RecentFileDao = db.recentFileDao()

  @Provides fun provideSearchHistoryDao(db: AppDatabase): SearchHistoryDao = db.searchHistoryDao()

  @Provides fun provideAppSettingsDao(db: AppDatabase): AppSettingsDao = db.appSettingsDao()

  @Provides fun provideRecycleBinDao(db: AppDatabase): RecycleBinDao = db.recycleBinDao()

  @Provides
  fun provideNetworkConnectionDao(db: AppDatabase): NetworkConnectionDao = db.networkConnectionDao()

  @Provides
  fun provideEncryptionRecordDao(db: AppDatabase): EncryptionRecordDao = db.encryptionRecordDao()

  @Provides
  fun provideDuplicateScanResultDao(db: AppDatabase): DuplicateScanResultDao =
    db.duplicateScanResultDao()

  @Provides
  fun provideFileOperationHistoryDao(db: AppDatabase): FileOperationHistoryDao =
    db.fileOperationHistoryDao()
}
