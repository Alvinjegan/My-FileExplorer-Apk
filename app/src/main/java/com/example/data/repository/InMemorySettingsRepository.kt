package com.example.data.repository

import com.example.domain.model.AppSettings
import com.example.domain.model.SortOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemorySettingsRepository @Inject constructor() : SettingsRepository {
  private val _settings = MutableStateFlow(AppSettings())
  override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
  override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

  private val _showHiddenFiles = MutableStateFlow(false)
  override val showHiddenFiles: StateFlow<Boolean> = _showHiddenFiles.asStateFlow()

  private val _viewMode = MutableStateFlow(ViewMode.LIST)
  override val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

  override suspend fun setThemeMode(mode: ThemeMode) {
    _themeMode.value = mode
    _settings.value = _settings.value.copy(themeMode = mode)
  }

  override suspend fun setShowHiddenFiles(enabled: Boolean) {
    _showHiddenFiles.value = enabled
    _settings.value = _settings.value.copy(showHiddenFiles = enabled)
  }

  override suspend fun setDefaultSortOption(sortOption: SortOption) {
    _settings.value = _settings.value.copy(defaultSortOption = sortOption)
  }

  override suspend fun setViewMode(mode: ViewMode) {
    _viewMode.value = mode
    _settings.value = _settings.value.copy(viewMode = mode)
  }

  override suspend fun setConfirmBeforeDelete(enabled: Boolean) {
    _settings.value = _settings.value.copy(confirmBeforeDelete = enabled)
  }

  override suspend fun setMoveToRecycleBinByDefault(enabled: Boolean) {
    _settings.value = _settings.value.copy(moveToRecycleBinByDefault = enabled)
  }
}
