package com.example.di

import com.example.core.dispatchers.DefaultDispatcherProvider
import com.example.core.dispatchers.DispatcherProvider
import com.example.data.repository.PhaseOneStorageOverviewRepository
import com.example.data.repository.RoomDuplicateScanRepository
import com.example.data.repository.RoomEncryptionRecordRepository
import com.example.data.repository.RoomFavoritesRepository
import com.example.data.repository.RoomFileOperationHistoryRepository
import com.example.data.repository.RoomNetworkConnectionRepository
import com.example.data.repository.RoomRecentFilesRepository
import com.example.data.repository.RoomRecycleBinRepository
import com.example.data.repository.RoomSearchHistoryRepository
import com.example.data.repository.RoomSettingsRepository
import com.example.domain.repository.DuplicateScanRepository
import com.example.domain.repository.EncryptionRecordRepository
import com.example.domain.repository.FavoritesRepository
import com.example.domain.repository.FileOperationHistoryRepository
import com.example.domain.repository.NetworkConnectionRepository
import com.example.domain.repository.RecentFilesRepository
import com.example.domain.repository.RecycleBinRepository
import com.example.domain.repository.SearchHistoryRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.StorageOverviewRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoreModule {
  @Provides
  @Singleton
  fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
  @Binds
  @Singleton
  abstract fun bindStorageOverviewRepository(
    impl: PhaseOneStorageOverviewRepository
  ): StorageOverviewRepository

  @Binds
  @Singleton
  abstract fun bindSettingsRepository(impl: RoomSettingsRepository): SettingsRepository

  @Binds
  @Singleton
  abstract fun bindFavoritesRepository(impl: RoomFavoritesRepository): FavoritesRepository

  @Binds
  @Singleton
  abstract fun bindRecentFilesRepository(impl: RoomRecentFilesRepository): RecentFilesRepository

  @Binds
  @Singleton
  abstract fun bindSearchHistoryRepository(
    impl: RoomSearchHistoryRepository
  ): SearchHistoryRepository

  @Binds
  @Singleton
  abstract fun bindRecycleBinRepository(impl: RoomRecycleBinRepository): RecycleBinRepository

  @Binds
  @Singleton
  abstract fun bindNetworkConnectionRepository(
    impl: RoomNetworkConnectionRepository
  ): NetworkConnectionRepository

  @Binds
  @Singleton
  abstract fun bindEncryptionRecordRepository(
    impl: RoomEncryptionRecordRepository
  ): EncryptionRecordRepository

  @Binds
  @Singleton
  abstract fun bindDuplicateScanRepository(
    impl: RoomDuplicateScanRepository
  ): DuplicateScanRepository

  @Binds
  @Singleton
  abstract fun bindFileOperationHistoryRepository(
    impl: RoomFileOperationHistoryRepository
  ): FileOperationHistoryRepository
}
