package com.example.presentation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.presentation.browse.BrowseAccessScreen
import com.example.presentation.browse.BrowseAccessViewModel
import com.example.presentation.browse.BrowseScreen
import com.example.presentation.browse.BrowseViewModel
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeViewModel
import com.example.domain.model.FileCategory
import com.example.presentation.media.ApksScreen
import com.example.presentation.media.ApksViewModel
import com.example.presentation.media.AudioScreen
import com.example.presentation.media.AudioViewModel
import com.example.presentation.media.DocumentsScreen
import com.example.presentation.media.DocumentsViewModel
import com.example.presentation.media.ImagesScreen
import com.example.presentation.media.ImagesViewModel
import com.example.presentation.media.VideosScreen
import com.example.presentation.media.VideosViewModel
import com.example.presentation.navigation.AppDestination
import com.example.presentation.screens.FavoritesScreen
import com.example.presentation.screens.FavoritesViewModel
import com.example.presentation.screens.ModuleStatusScreen
import com.example.presentation.screens.RecentFilesScreen
import com.example.presentation.screens.RecentFilesViewModel
import com.example.presentation.screens.RecycleBinScreen
import com.example.presentation.screens.RecycleBinViewModel
import com.example.presentation.screens.SecondaryModuleScreen
import com.example.presentation.settings.SettingsScreen
import com.example.presentation.settings.SettingsViewModel
import com.example.ui.theme.MyFileExplorerTheme

private data class TopLevelItem(
  val route: AppDestination,
  @StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val topLevelItems =
  listOf(
    TopLevelItem(
      route = AppDestination.Home,
      labelRes = R.string.nav_home,
      selectedIcon = Icons.Filled.Home,
      unselectedIcon = Icons.Outlined.Home,
      testTag = "nav_item_home",
    ),
    TopLevelItem(
      route = AppDestination.Browse,
      labelRes = R.string.nav_browse,
      selectedIcon = Icons.Filled.Folder,
      unselectedIcon = Icons.Outlined.Folder,
      testTag = "nav_item_browse",
    ),
    TopLevelItem(
      route = AppDestination.Clean,
      labelRes = R.string.nav_clean,
      selectedIcon = Icons.Filled.CleaningServices,
      unselectedIcon = Icons.Outlined.CleaningServices,
      testTag = "nav_item_clean",
    ),
    TopLevelItem(
      route = AppDestination.Tools,
      labelRes = R.string.nav_tools,
      selectedIcon = Icons.Filled.Build,
      unselectedIcon = Icons.Outlined.Build,
      testTag = "nav_item_tools",
    ),
  )

@Composable
fun MyFileExplorerRoot(
  settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
  val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  val isTopLevel =
    currentDestination?.let { dest ->
      dest.hasRoute<AppDestination.Home>() ||
        dest.hasRoute<AppDestination.Browse>() ||
        dest.hasRoute<AppDestination.Clean>() ||
        dest.hasRoute<AppDestination.Tools>()
    } ?: true

  val navigateToTopLevel: (AppDestination) -> Unit = { target ->
    navController.navigate(target) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  MyFileExplorerTheme(themeMode = settingsState.themeMode) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavigationRail = maxWidth >= 600.dp

      Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          if (isTopLevel && !useNavigationRail) {
            NavigationBar(windowInsets = WindowInsets.navigationBars) {
              topLevelItems.forEach { item ->
                val selected =
                  when (item.route) {
                    AppDestination.Home -> currentDestination?.hasRoute<AppDestination.Home>() == true
                    AppDestination.Browse ->
                      currentDestination?.hasRoute<AppDestination.Browse>() == true ||
                        currentDestination?.hasRoute<AppDestination.StorageAccess>() == true
                    AppDestination.Clean -> currentDestination?.hasRoute<AppDestination.Clean>() == true
                    AppDestination.Tools -> currentDestination?.hasRoute<AppDestination.Tools>() == true
                    else -> false
                  }
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTopLevel(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = stringResource(item.labelRes),
                    )
                  },
                  label = { Text(text = stringResource(item.labelRes)) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (isTopLevel && useNavigationRail) {
            NavigationRail {
              topLevelItems.forEach { item ->
                val selected =
                  when (item.route) {
                    AppDestination.Home -> currentDestination?.hasRoute<AppDestination.Home>() == true
                    AppDestination.Browse ->
                      currentDestination?.hasRoute<AppDestination.Browse>() == true ||
                        currentDestination?.hasRoute<AppDestination.StorageAccess>() == true
                    AppDestination.Clean -> currentDestination?.hasRoute<AppDestination.Clean>() == true
                    AppDestination.Tools -> currentDestination?.hasRoute<AppDestination.Tools>() == true
                    else -> false
                  }
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToTopLevel(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = stringResource(item.labelRes),
                    )
                  },
                  label = { Text(text = stringResource(item.labelRes)) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            NavHost(
              navController = navController,
              startDestination = AppDestination.Home,
            ) {
              composable<AppDestination.Home> {
                val homeViewModel: HomeViewModel = hiltViewModel()
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                  uiState = homeState,
                  onNavigate = { destination -> navController.navigate(destination) },
                )
              }

              composable<AppDestination.Browse> {
                val browseViewModel: BrowseViewModel = hiltViewModel()
                val browseState by browseViewModel.uiState.collectAsStateWithLifecycle()
                BrowseScreen(
                  uiState = browseState,
                  effects = browseViewModel.effects,
                  onRefresh = browseViewModel::refresh,
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onOpenRecycleBin = { navController.navigate(AppDestination.RecycleBin) },
                  onOpenDashboard = browseViewModel::loadDashboard,
                  onOpenInternalStorage = browseViewModel::openInternalStorage,
                  onOpenDownloads = browseViewModel::openDownloadsFolder,
                  onOpenAppStorage = browseViewModel::openAppStorage,
                  onOpenVolume = browseViewModel::openVolume,
                  onOpenCategory = { category, label ->
                    when (category) {
                      FileCategory.IMAGES -> navController.navigate(AppDestination.Images)
                      FileCategory.VIDEOS -> navController.navigate(AppDestination.Videos)
                      FileCategory.AUDIO -> navController.navigate(AppDestination.Audio)
                      FileCategory.DOCUMENTS -> navController.navigate(AppDestination.Documents)
                      FileCategory.APKS -> navController.navigate(AppDestination.Apks)
                      FileCategory.DOWNLOADS -> browseViewModel.openDownloadsFolder()
                      FileCategory.ARCHIVES,
                      FileCategory.OTHER -> browseViewModel.openCategory(category, label)
                    }
                  },
                  onOpenSafTree = browseViewModel::openSafTree,
                  onNavigateToLocalBreadcrumb = browseViewModel::navigateToLocalBreadcrumb,
                  onNavigateToSafBreadcrumb = browseViewModel::navigateToSafBreadcrumb,
                  onNavigateUp = browseViewModel::navigateUp,
                  onItemClicked = browseViewModel::onItemClicked,
                  onToggleSelection = browseViewModel::toggleSelection,
                  onSelectAll = browseViewModel::selectAll,
                  onToggleSelectAll = browseViewModel::toggleSelectAll,
                  onClearSelection = browseViewModel::clearSelection,
                  onToggleFavorite = browseViewModel::toggleFavorite,
                  onFavoriteSelected = browseViewModel::favoriteSelected,
                  onShareItem = browseViewModel::shareItem,
                  onShareSelected = browseViewModel::shareSelected,
                  onShowProperties = browseViewModel::showProperties,
                  onPropertiesSelected = browseViewModel::showPropertiesForSelected,
                  onDismissProperties = browseViewModel::dismissProperties,
                  onOpenCreateFolder = browseViewModel::openCreateFolderDialog,
                  onDismissCreateFolder = browseViewModel::dismissCreateFolderDialog,
                  onCreateFolder = browseViewModel::createFolder,
                  onOpenRename = browseViewModel::openRenameDialog,
                  onOpenRenameSelected = browseViewModel::openRenameForSelected,
                  onDismissRename = browseViewModel::dismissRenameDialog,
                  onConfirmRename = browseViewModel::renameItem,
                  onCopyItem = browseViewModel::copyItem,
                  onCopySelected = browseViewModel::copySelected,
                  onCutItem = browseViewModel::cutItem,
                  onCutSelected = browseViewModel::cutSelected,
                  onPasteHere = browseViewModel::pasteClipboardHere,
                  onClearClipboard = browseViewModel::clearClipboard,
                  onRequestDeleteItem = browseViewModel::requestDeleteItem,
                  onRequestDeleteSelected = browseViewModel::requestDeleteSelected,
                  onDismissDelete = browseViewModel::dismissDeleteDialog,
                  onConfirmDelete = browseViewModel::confirmDelete,
                  onResolveConflict = browseViewModel::resolvePendingConflict,
                  onCancelOperation = browseViewModel::cancelActiveOperation,
                  onSearchQueryChange = browseViewModel::onSearchQueryChange,
                  onSearchSubmit = browseViewModel::submitSearch,
                  onClearSearch = browseViewModel::clearSearch,
                  onSortSelected = browseViewModel::onSortSelected,
                  onToggleViewMode = browseViewModel::onToggleViewMode,
                  onRuntimePermissionsResult = browseViewModel::onRuntimePermissionsResult,
                  onSafTreeSelected = browseViewModel::onSafTreeSelected,
                  onGetManageAllFilesIntent = browseViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.StorageAccess> {
                val browseAccessViewModel: BrowseAccessViewModel = hiltViewModel()
                val browseState by browseAccessViewModel.uiState.collectAsStateWithLifecycle()
                BrowseAccessScreen(
                  uiState = browseState,
                  onRefreshPermissions = browseAccessViewModel::refreshPermissions,
                  onRuntimePermissionsResult = browseAccessViewModel::onRuntimePermissionsResult,
                  onSafTreeSelected = browseAccessViewModel::onSafTreeSelected,
                  onRevokeSafTree = browseAccessViewModel::revokeSafTree,
                  onDismissRationale = browseAccessViewModel::dismissRationale,
                  onDismissRevocationWarning = browseAccessViewModel::dismissRevocationWarning,
                  onGetManageAllFilesIntent = browseAccessViewModel::manageAllFilesIntent,
                  onGetAppSettingsIntent = browseAccessViewModel::appSettingsIntent,
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.Clean> {
                ModuleStatusScreen(
                  title = stringResource(R.string.clean_phase_title),
                  description = stringResource(R.string.clean_phase_body),
                  icon = Icons.Filled.CleaningServices,
                  testTag = "clean_screen",
                )
              }

              composable<AppDestination.Tools> {
                ModuleStatusScreen(
                  title = stringResource(R.string.tools_phase_title),
                  description = stringResource(R.string.tools_phase_body),
                  icon = Icons.Filled.Build,
                  testTag = "tools_screen",
                )
              }

              composable<AppDestination.Favorites> {
                val favoritesViewModel: FavoritesViewModel = hiltViewModel()
                val favorites by favoritesViewModel.favorites.collectAsStateWithLifecycle()
                FavoritesScreen(
                  favorites = favorites,
                  openIntents = favoritesViewModel.openIntent,
                  onOpenFavorite = favoritesViewModel::openFavorite,
                  onOpenDirectoryInBrowse = { navigateToTopLevel(AppDestination.Browse) },
                  onRemoveFavorite = favoritesViewModel::removeFavorite,
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.Recent> {
                val recentViewModel: RecentFilesViewModel = hiltViewModel()
                val recents by recentViewModel.recentFiles.collectAsStateWithLifecycle()
                RecentFilesScreen(
                  recentFiles = recents,
                  openIntents = recentViewModel.openIntent,
                  onOpenRecent = recentViewModel::openRecent,
                  onRemoveRecent = recentViewModel::removeRecent,
                  onClearAll = recentViewModel::clearAll,
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.Network> {
                SecondaryModuleScreen(
                  title = stringResource(R.string.module_network),
                  description = stringResource(R.string.network_phase_body),
                  icon = Icons.Filled.CloudQueue,
                  testTag = "network_screen",
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.Encryption> {
                SecondaryModuleScreen(
                  title = stringResource(R.string.module_encryption),
                  description = stringResource(R.string.encryption_phase_body),
                  icon = Icons.Filled.EnhancedEncryption,
                  testTag = "encryption_screen",
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.RecycleBin> {
                val recycleBinViewModel: RecycleBinViewModel = hiltViewModel()
                val recycleState by recycleBinViewModel.uiState.collectAsStateWithLifecycle()
                RecycleBinScreen(
                  uiState = recycleState,
                  messages = recycleBinViewModel.messages,
                  onRestoreItem = recycleBinViewModel::restoreItem,
                  onRequestPermanentDelete = recycleBinViewModel::requestPermanentDelete,
                  onDismissPermanentDelete = recycleBinViewModel::dismissPermanentDelete,
                  onConfirmPermanentDelete = recycleBinViewModel::confirmPermanentDelete,
                  onRequestEmptyBin = recycleBinViewModel::requestEmptyBin,
                  onDismissEmptyBin = recycleBinViewModel::dismissEmptyBin,
                  onConfirmEmptyBin = recycleBinViewModel::confirmEmptyBin,
                  onNavigateBack = { navController.popBackStack() },
                )
              }

              composable<AppDestination.Images> {
                val imagesViewModel: ImagesViewModel = hiltViewModel()
                val imagesState by imagesViewModel.uiState.collectAsStateWithLifecycle()
                ImagesScreen(
                  uiState = imagesState,
                  effects = imagesViewModel.effects,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onRefresh = imagesViewModel::refresh,
                  onLoadMore = imagesViewModel::loadMore,
                  onSearchQueryChange = imagesViewModel::onSearchQueryChange,
                  onClearSearch = imagesViewModel::clearSearch,
                  onSortSelected = imagesViewModel::onSortSelected,
                  onImageClick = imagesViewModel::onImageClicked,
                  onCloseViewer = imagesViewModel::closeViewer,
                  onToggleSelection = imagesViewModel::toggleSelection,
                  onToggleSelectAll = imagesViewModel::toggleSelectAll,
                  onClearSelection = imagesViewModel::clearSelection,
                  onToggleFavorite = imagesViewModel::toggleFavorite,
                  onFavoriteSelected = imagesViewModel::favoriteSelected,
                  onShareItem = imagesViewModel::shareItem,
                  onShareSelected = imagesViewModel::shareSelected,
                  onRequestDeleteItem = imagesViewModel::requestDeleteItem,
                  onRequestDeleteSelected = imagesViewModel::requestDeleteSelected,
                  onDismissDelete = imagesViewModel::dismissDeleteDialog,
                  onConfirmDelete = imagesViewModel::confirmDelete,
                  onRuntimePermissionsResult = imagesViewModel::onRuntimePermissionsResult,
                  onGetManageAllFilesIntent = imagesViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.Videos> {
                val videosViewModel: VideosViewModel = hiltViewModel()
                val videosState by videosViewModel.uiState.collectAsStateWithLifecycle()
                VideosScreen(
                  uiState = videosState,
                  effects = videosViewModel.effects,
                  loadThumbnail = videosViewModel::loadThumbnail,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onRefresh = videosViewModel::refresh,
                  onLoadMore = videosViewModel::loadMore,
                  onSearchQueryChange = videosViewModel::onSearchQueryChange,
                  onClearSearch = videosViewModel::clearSearch,
                  onSortSelected = videosViewModel::onSortSelected,
                  onVideoClick = videosViewModel::onVideoClicked,
                  onOpenWithChooser = videosViewModel::openWithChooser,
                  onToggleSelection = videosViewModel::toggleSelection,
                  onToggleSelectAll = videosViewModel::toggleSelectAll,
                  onClearSelection = videosViewModel::clearSelection,
                  onToggleFavorite = videosViewModel::toggleFavorite,
                  onFavoriteSelected = videosViewModel::favoriteSelected,
                  onShareItem = videosViewModel::shareItem,
                  onShareSelected = videosViewModel::shareSelected,
                  onRequestDeleteItem = videosViewModel::requestDeleteItem,
                  onRequestDeleteSelected = videosViewModel::requestDeleteSelected,
                  onDismissDelete = videosViewModel::dismissDeleteDialog,
                  onConfirmDelete = videosViewModel::confirmDelete,
                  onRuntimePermissionsResult = videosViewModel::onRuntimePermissionsResult,
                  onGetManageAllFilesIntent = videosViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.Audio> {
                val audioViewModel: AudioViewModel = hiltViewModel()
                val audioState by audioViewModel.uiState.collectAsStateWithLifecycle()
                val playbackState by audioViewModel.playbackState.collectAsStateWithLifecycle()
                AudioScreen(
                  uiState = audioState,
                  playbackState = playbackState,
                  effects = audioViewModel.effects,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onRefresh = audioViewModel::refresh,
                  onLoadMore = audioViewModel::loadMore,
                  onSearchQueryChange = audioViewModel::onSearchQueryChange,
                  onClearSearch = audioViewModel::clearSearch,
                  onSortSelected = audioViewModel::onSortSelected,
                  onTrackClick = audioViewModel::onTrackClicked,
                  onToggleTrackPlay = audioViewModel::toggleTrackPlayback,
                  onToggleActivePlayPause = audioViewModel::togglePlayPauseActive,
                  onSeekTo = audioViewModel::seekTo,
                  onStopPlayback = audioViewModel::stopPlayback,
                  onOpenExternalPlayer = audioViewModel::openInExternalPlayer,
                  onToggleSelection = audioViewModel::toggleSelection,
                  onToggleSelectAll = audioViewModel::toggleSelectAll,
                  onClearSelection = audioViewModel::clearSelection,
                  onToggleFavorite = audioViewModel::toggleFavorite,
                  onFavoriteSelected = audioViewModel::favoriteSelected,
                  onShareItem = audioViewModel::shareItem,
                  onShareSelected = audioViewModel::shareSelected,
                  onRequestDeleteItem = audioViewModel::requestDeleteItem,
                  onRequestDeleteSelected = audioViewModel::requestDeleteSelected,
                  onDismissDelete = audioViewModel::dismissDeleteDialog,
                  onConfirmDelete = audioViewModel::confirmDelete,
                  onRuntimePermissionsResult = audioViewModel::onRuntimePermissionsResult,
                  onGetManageAllFilesIntent = audioViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.Documents> {
                val documentsViewModel: DocumentsViewModel = hiltViewModel()
                val docsState by documentsViewModel.uiState.collectAsStateWithLifecycle()
                DocumentsScreen(
                  uiState = docsState,
                  effects = documentsViewModel.effects,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onRefresh = documentsViewModel::refresh,
                  onLoadMore = documentsViewModel::loadMore,
                  onFilterSelected = documentsViewModel::onFilterSelected,
                  onSearchQueryChange = documentsViewModel::onSearchQueryChange,
                  onClearSearch = documentsViewModel::clearSearch,
                  onSortSelected = documentsViewModel::onSortSelected,
                  onDocumentClick = documentsViewModel::onDocumentClicked,
                  onOpenWithChooser = documentsViewModel::openWithChooser,
                  onDismissNoViewerPrompt = documentsViewModel::dismissNoViewerPrompt,
                  onToggleSelection = documentsViewModel::toggleSelection,
                  onToggleSelectAll = documentsViewModel::toggleSelectAll,
                  onClearSelection = documentsViewModel::clearSelection,
                  onToggleFavorite = documentsViewModel::toggleFavorite,
                  onFavoriteSelected = documentsViewModel::favoriteSelected,
                  onShareItem = documentsViewModel::shareItem,
                  onShareSelected = documentsViewModel::shareSelected,
                  onRequestDeleteItem = documentsViewModel::requestDeleteItem,
                  onRequestDeleteSelected = documentsViewModel::requestDeleteSelected,
                  onDismissDelete = documentsViewModel::dismissDeleteDialog,
                  onConfirmDelete = documentsViewModel::confirmDelete,
                  onRuntimePermissionsResult = documentsViewModel::onRuntimePermissionsResult,
                  onGetManageAllFilesIntent = documentsViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.Apks> {
                val apksViewModel: ApksViewModel = hiltViewModel()
                val apksState by apksViewModel.uiState.collectAsStateWithLifecycle()
                ApksScreen(
                  uiState = apksState,
                  effects = apksViewModel.effects,
                  onNavigateBack = { navController.popBackStack() },
                  onOpenStorageAccess = { navController.navigate(AppDestination.StorageAccess) },
                  onRefresh = apksViewModel::refresh,
                  onLoadMore = apksViewModel::loadMore,
                  onSearchQueryChange = apksViewModel::onSearchQueryChange,
                  onClearSearch = apksViewModel::clearSearch,
                  onSortSelected = apksViewModel::onSortSelected,
                  onApkClick = apksViewModel::onApkClicked,
                  onRequestInstall = apksViewModel::requestInstall,
                  onConfirmInstallWarning = apksViewModel::confirmInstallWarning,
                  onOpenUnknownSourcesSettings = apksViewModel::openUnknownSourcesSettings,
                  onDismissInstallDialogs = apksViewModel::dismissInstallDialogs,
                  onToggleSelection = apksViewModel::toggleSelection,
                  onToggleSelectAll = apksViewModel::toggleSelectAll,
                  onClearSelection = apksViewModel::clearSelection,
                  onToggleFavorite = apksViewModel::toggleFavorite,
                  onFavoriteSelected = apksViewModel::favoriteSelected,
                  onShareItem = apksViewModel::shareItem,
                  onShareSelected = apksViewModel::shareSelected,
                  onRequestDeleteItem = apksViewModel::requestDeleteItem,
                  onRequestDeleteSelected = apksViewModel::requestDeleteSelected,
                  onDismissDelete = apksViewModel::dismissDeleteDialog,
                  onConfirmDelete = apksViewModel::confirmDelete,
                  onRuntimePermissionsResult = apksViewModel::onRuntimePermissionsResult,
                  onGetManageAllFilesIntent = apksViewModel::manageAllFilesIntent,
                )
              }

              composable<AppDestination.Settings> {
                SettingsScreen(
                  uiState = settingsState,
                  onThemeModeSelected = settingsViewModel::onThemeModeSelected,
                  onShowHiddenFilesChanged = settingsViewModel::onShowHiddenFilesChanged,
                  onConfirmBeforeDeleteChanged = settingsViewModel::onConfirmBeforeDeleteChanged,
                  onMoveToRecycleBinChanged = settingsViewModel::onMoveToRecycleBinChanged,
                  onNavigateBack = { navController.popBackStack() },
                )
              }
            }
          }
        }
      }
    }
  }
}
