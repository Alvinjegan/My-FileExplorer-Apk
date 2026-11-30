package com.example.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val showHiddenFiles: Boolean = false,
  val confirmBeforeDelete: Boolean = true,
  val moveToRecycleBinByDefault: Boolean = true,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  val uiState: StateFlow<SettingsUiState> =
    settingsRepository.settings
      .map { appSettings ->
        SettingsUiState(
          themeMode = appSettings.themeMode,
          showHiddenFiles = appSettings.showHiddenFiles,
          confirmBeforeDelete = appSettings.confirmBeforeDelete,
          moveToRecycleBinByDefault = appSettings.moveToRecycleBinByDefault,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
      )

  fun onThemeModeSelected(mode: ThemeMode) {
    viewModelScope.launch { settingsRepository.setThemeMode(mode) }
  }

  fun onShowHiddenFilesChanged(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setShowHiddenFiles(enabled) }
  }

  fun onConfirmBeforeDeleteChanged(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setConfirmBeforeDelete(enabled) }
  }

  fun onMoveToRecycleBinChanged(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setMoveToRecycleBinByDefault(enabled) }
  }
}
