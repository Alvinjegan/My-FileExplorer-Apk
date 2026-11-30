package com.example.data.repository

import com.example.core.dispatchers.DispatcherProvider
import com.example.database.dao.AppSettingsDao
import com.example.database.entity.AppSettingsEntity
import com.example.domain.model.AppSettings
import com.example.domain.model.SortOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomSettingsRepository @Inject constructor(
  private val appSettingsDao: AppSettingsDao,
  private val dispatchers: DispatcherProvider,
) : SettingsRepository {

  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

  override val settings: Flow<AppSettings> =
    appSettingsDao.observeSettings().map { entity -> entity?.toDomain() ?: AppSettings() }

  override val themeMode: StateFlow<ThemeMode> =
    settings
      .map { it.themeMode }
      .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(0L),
        initialValue = ThemeMode.SYSTEM,
      )

  override val showHiddenFiles: StateFlow<Boolean> =
    settings
      .map { it.showHiddenFiles }
      .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(0L),
        initialValue = false,
      )

  override val viewMode: StateFlow<ViewMode> =
    settings
      .map { it.viewMode }
      .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(0L),
        initialValue = ViewMode.LIST,
      )

  override suspend fun setThemeMode(mode: ThemeMode) {
    updateSettings { it.copy(themeMode = mode.name) }
  }

  override suspend fun setShowHiddenFiles(enabled: Boolean) {
    updateSettings { it.copy(showHiddenFiles = enabled) }
  }

  override suspend fun setDefaultSortOption(sortOption: SortOption) {
    updateSettings { it.copy(defaultSortOption = sortOption.name) }
  }

  override suspend fun setViewMode(mode: ViewMode) {
    updateSettings { it.copy(viewMode = mode.name) }
  }

  override suspend fun setConfirmBeforeDelete(enabled: Boolean) {
    updateSettings { it.copy(confirmBeforeDelete = enabled) }
  }

  override suspend fun setMoveToRecycleBinByDefault(enabled: Boolean) {
    updateSettings { it.copy(moveToRecycleBinByDefault = enabled) }
  }

  private suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
    withContext(dispatchers.io) {
      val current = appSettingsDao.getSettingsOnce() ?: AppSettingsEntity()
      val updated = transform(current).copy(updatedAtEpochMs = System.currentTimeMillis())
      appSettingsDao.upsert(updated)
    }
  }

  private fun AppSettingsEntity.toDomain(): AppSettings =
    AppSettings(
      themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM),
      showHiddenFiles = showHiddenFiles,
      defaultSortOption =
        runCatching { SortOption.valueOf(defaultSortOption) }.getOrDefault(SortOption.NAME_ASC),
      viewMode = runCatching { ViewMode.valueOf(viewMode) }.getOrDefault(ViewMode.LIST),
      confirmBeforeDelete = confirmBeforeDelete,
      moveToRecycleBinByDefault = moveToRecycleBinByDefault,
    )
}
