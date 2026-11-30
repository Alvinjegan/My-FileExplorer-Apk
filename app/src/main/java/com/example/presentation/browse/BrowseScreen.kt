package com.example.presentation.browse

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.ConflictAction
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.domain.model.StorageVolumeInfo
import com.example.domain.model.ViewMode
import com.example.storage.CategoryStorageInfo
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.roundToInt

@Composable
fun BrowseScreen(
  uiState: BrowseUiState,
  effects: Flow<BrowseEffect> = emptyFlow(),
  onRefresh: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onOpenRecycleBin: () -> Unit = {},
  onOpenDashboard: () -> Unit,
  onOpenInternalStorage: () -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenAppStorage: () -> Unit,
  onOpenVolume: (StorageVolumeInfo) -> Unit,
  onOpenCategory: (FileCategory, String) -> Unit,
  onOpenSafTree: (String, String) -> Unit,
  onNavigateToLocalBreadcrumb: (String) -> Unit,
  onNavigateToSafBreadcrumb: (Int) -> Unit,
  onNavigateUp: () -> Boolean,
  onItemClicked: (FileItem) -> Unit,
  onToggleSelection: (String) -> Unit,
  onSelectAll: () -> Unit,
  onToggleSelectAll: () -> Unit = onSelectAll,
  onClearSelection: () -> Unit,
  onToggleFavorite: (FileItem) -> Unit,
  onFavoriteSelected: () -> Unit = {},
  onShareItem: (FileItem) -> Unit,
  onShareSelected: () -> Unit,
  onShowProperties: (FileItem) -> Unit,
  onPropertiesSelected: () -> Unit = {},
  onDismissProperties: () -> Unit,
  onOpenCreateFolder: () -> Unit = {},
  onDismissCreateFolder: () -> Unit = {},
  onCreateFolder: (String) -> Unit = {},
  onOpenRename: (FileItem) -> Unit = {},
  onOpenRenameSelected: () -> Unit = {},
  onDismissRename: () -> Unit = {},
  onConfirmRename: (FileItem, String, Boolean) -> Unit = { _, _, _ -> },
  onCopyItem: (FileItem) -> Unit = {},
  onCopySelected: () -> Unit = {},
  onCutItem: (FileItem) -> Unit = {},
  onCutSelected: () -> Unit = {},
  onPasteHere: () -> Unit = {},
  onClearClipboard: () -> Unit = {},
  onRequestDeleteItem: (FileItem) -> Unit = {},
  onRequestDeleteSelected: () -> Unit = {},
  onDismissDelete: () -> Unit = {},
  onConfirmDelete: (Boolean) -> Unit = {},
  onResolveConflict: (ConflictAction, Boolean) -> Unit = { _, _ -> },
  onCancelOperation: () -> Unit = {},
  onSearchQueryChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onToggleViewMode: () -> Unit,
  onRuntimePermissionsResult: (Map<String, Boolean>) -> Unit,
  onSafTreeSelected: (Uri?) -> Unit,
  onGetManageAllFilesIntent: () -> Intent,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }

  BackHandler(enabled = uiState.location !is BrowseLocation.Dashboard || uiState.isSelectionMode) {
    onNavigateUp()
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        onRefresh()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(effects) {
    effects.collect { effect ->
      when (effect) {
        is BrowseEffect.LaunchIntent -> {
          try {
            context.startActivity(effect.intent)
          } catch (_: ActivityNotFoundException) {
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "file"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to open file")
          }
        }
        is BrowseEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
      }
    }
  }

  val mediaPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = onRuntimePermissionsResult,
    )

  val safTreeLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
      onResult = onSafTreeSelected,
    )

  val showCreateFab = uiState.canCreateOrPasteHere && !uiState.isSelectionMode

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("browse_screen"),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    floatingActionButton = {
      if (showCreateFab) {
        FloatingActionButton(
          onClick = onOpenCreateFolder,
          modifier = Modifier.testTag("create_folder_fab"),
        ) {
          Icon(
            imageVector = Icons.Filled.CreateNewFolder,
            contentDescription = stringResource(R.string.action_create_folder),
          )
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (uiState.isSelectionMode) {
          SelectionActionBar(
            selectedCount = uiState.selectedIds.size,
            allSelected = uiState.allSelected,
            onClearSelection = onClearSelection,
            onToggleSelectAll = onToggleSelectAll,
            onCopySelected = onCopySelected,
            onCutSelected = onCutSelected,
            onShareSelected = onShareSelected,
            onDeleteSelected = onRequestDeleteSelected,
            onRenameSelected = onOpenRenameSelected,
            onFavoriteSelected = onFavoriteSelected,
            onPropertiesSelected = onPropertiesSelected,
          )
        } else {
          BrowseSearchAndToolbar(
            searchQuery = uiState.searchQuery,
            sortOption = uiState.sortOption,
            viewMode = uiState.viewMode,
            onSearchQueryChange = onSearchQueryChange,
            onSearchSubmit = onSearchSubmit,
            onClearSearch = onClearSearch,
            onSortSelected = onSortSelected,
            onToggleViewMode = onToggleViewMode,
            onOpenRecycleBin = onOpenRecycleBin,
            onOpenStorageAccess = onOpenStorageAccess,
          )
        }

        uiState.clipboard?.let { activeClipboard ->
          ClipboardPasteBar(
            clipboard = activeClipboard,
            canPasteHere = uiState.canCreateOrPasteHere,
            onPasteHere = onPasteHere,
            onClearClipboard = onClearClipboard,
          )
        }

        if (uiState.location is BrowseLocation.Dashboard) {
          DashboardContent(
            uiState = uiState,
            onGrantMediaClick = {
              mediaPermissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
            },
            onAllFilesClick = { context.startActivity(onGetManageAllFilesIntent()) },
            onAddSafClick = { safTreeLauncher.launch(null) },
            onOpenVolume = onOpenVolume,
            onOpenInternalStorage = onOpenInternalStorage,
            onOpenDownloads = onOpenDownloads,
            onOpenAppStorage = onOpenAppStorage,
            onOpenSafTree = onOpenSafTree,
            onOpenCategory = onOpenCategory,
          )
        } else {
          val crumbs =
            buildBreadcrumbsForLocation(
              location = uiState.location,
              localBreadcrumbs = uiState.localBreadcrumbs(),
              dashboardLabel = stringResource(R.string.browse_title),
              onOpenDashboard = onOpenDashboard,
              onNavigateToLocalBreadcrumb = onNavigateToLocalBreadcrumb,
              onNavigateToSafBreadcrumb = onNavigateToSafBreadcrumb,
            )

          BreadcrumbBar(
            crumbs = crumbs,
            onNavigateUp = { onNavigateUp() },
          )

          DirectoryListingContent(
            uiState = uiState,
            hasFab = showCreateFab,
            onItemClicked = onItemClicked,
            onToggleSelection = onToggleSelection,
            onRename = onOpenRename,
            onCopy = onCopyItem,
            onCut = onCutItem,
            onToggleFavorite = onToggleFavorite,
            onShareItem = onShareItem,
            onShowProperties = onShowProperties,
            onDelete = onRequestDeleteItem,
            onAllFilesClick = { context.startActivity(onGetManageAllFilesIntent()) },
            onAddSafClick = { safTreeLauncher.launch(null) },
            onNavigateUp = { onNavigateUp() },
          )
        }
      }
    }
  }

  uiState.propertiesTarget?.let { target ->
    FilePropertiesDialog(item = target, onDismiss = onDismissProperties)
  }

  if (uiState.showCreateFolderDialog) {
    CreateFolderDialog(
      onDismiss = onDismissCreateFolder,
      onCreate = onCreateFolder,
    )
  }

  uiState.renameTarget?.let { target ->
    RenameFileDialog(
      item = target,
      onDismiss = onDismissRename,
      onConfirm = { newName, preserveExtensionIfOmitted ->
        onConfirmRename(target, newName, preserveExtensionIfOmitted)
      },
    )
  }

  if (uiState.deleteTargets.isNotEmpty()) {
    DeleteConfirmationDialog(
      targets = uiState.deleteTargets,
      defaultMoveToRecycleBin = uiState.moveToRecycleBinByDefault,
      onDismiss = onDismissDelete,
      onConfirm = onConfirmDelete,
    )
  }

  uiState.activeProgress?.let { progress ->
    OperationProgressDialog(
      progress = progress,
      onCancel = onCancelOperation,
    )
  }

  uiState.pendingConflict?.let { conflict ->
    FileConflictDialog(
      conflict = conflict,
      onResolve = onResolveConflict,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardContent(
  uiState: BrowseUiState,
  onGrantMediaClick: () -> Unit,
  onAllFilesClick: () -> Unit,
  onAddSafClick: () -> Unit,
  onOpenVolume: (StorageVolumeInfo) -> Unit,
  onOpenInternalStorage: () -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenAppStorage: () -> Unit,
  onOpenSafTree: (String, String) -> Unit,
  onOpenCategory: (FileCategory, String) -> Unit,
) {
  val access = uiState.accessState
  val needsPermissionBanner =
    !access.hasAllFilesAccess && !access.hasAnyMediaAccess && access.persistedSafGrants.isEmpty()

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("browse_dashboard_list"),
    contentPadding = PaddingValues(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      AnimatedVisibility(visible = needsPermissionBanner) {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("browse_permission_banner"),
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
            ),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
              )
              Text(
                text = stringResource(R.string.browse_permission_banner_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
            Text(
              text = stringResource(R.string.browse_permission_banner_body),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilledTonalButton(
                onClick = onGrantMediaClick,
                modifier = Modifier.testTag("browse_grant_media_button"),
              ) {
                Text(stringResource(R.string.perm_grant_media_btn))
              }
              OutlinedButton(
                onClick = onAllFilesClick,
                modifier = Modifier.testTag("browse_all_files_button"),
              ) {
                Text(stringResource(R.string.perm_manage_all_files_btn))
              }
              OutlinedButton(
                onClick = onAddSafClick,
                modifier = Modifier.testTag("browse_add_saf_button"),
              ) {
                Text(stringResource(R.string.perm_add_saf_folder_btn))
              }
            }
          }
        }
      }
    }

    if (uiState.isLoading && uiState.storageSummary == null) {
      item {
        Box(
          modifier = Modifier.fillMaxWidth().padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      }
    }

    uiState.storageSummary?.let { summary ->
      item {
        Text(
          text = stringResource(R.string.browse_storage_devices_title),
          style = MaterialTheme.typography.titleMedium,
        )
      }

      items(summary.volumes, key = { it.id }) { volume ->
        VolumeCard(volume = volume, onClick = { onOpenVolume(volume) })
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.quick_access_title),
          style = MaterialTheme.typography.titleMedium,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickLocationTile(
            label = stringResource(R.string.browse_internal_storage),
            icon = Icons.Filled.Smartphone,
            testTag = "quick_loc_internal",
            onClick = onOpenInternalStorage,
            modifier = Modifier.weight(1f),
          )
          QuickLocationTile(
            label = stringResource(R.string.browse_downloads),
            icon = Icons.Filled.Download,
            testTag = "quick_loc_downloads",
            onClick = onOpenDownloads,
            modifier = Modifier.weight(1f),
          )
        }
        QuickLocationTile(
          label = stringResource(R.string.browse_app_storage),
          icon = Icons.Filled.FolderSpecial,
          testTag = "quick_loc_app",
          onClick = onOpenAppStorage,
          modifier = Modifier.fillMaxWidth(),
        )
        access.persistedSafGrants.forEachIndexed { index, grant ->
          QuickLocationTile(
            label = grant.displayName,
            icon = Icons.Filled.FolderOpen,
            testTag = "quick_loc_saf_$index",
            onClick = { onOpenSafTree(grant.uriString, grant.displayName) },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    val categories = uiState.storageSummary?.categories ?: defaultEmptyCategories()
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.browse_categories_title),
          style = MaterialTheme.typography.titleMedium,
        )
        categories.chunked(2).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { catInfo ->
              val label = categoryLabel(catInfo.category)
              CategoryTile(
                info = catInfo,
                label = label,
                onClick = { onOpenCategory(catInfo.category, label) },
                modifier = Modifier.weight(1f),
              )
            }
            if (rowItems.size == 1) {
              Box(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VolumeCard(
  volume: StorageVolumeInfo,
  onClick: () -> Unit,
) {
  val usedFraction = ByteFormatter.usedFraction(volume.usedBytes, volume.totalBytes)
  val percentUsed = (usedFraction * 100f).roundToInt()

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onClick)
        .testTag("volume_card_${volume.id}"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector =
                if (volume.isPrimary) Icons.Filled.PhoneAndroid else Icons.Filled.Storage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Column {
            Text(
              text = volume.label,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                stringResource(
                  R.string.storage_used_of_total,
                  ByteFormatter.format(volume.usedBytes),
                  ByteFormatter.format(volume.totalBytes),
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = stringResource(R.string.storage_percent_used, percentUsed),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.storage_free_remaining, ByteFormatter.format(volume.freeBytes)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }

      LinearProgressIndicator(
        progress = { usedFraction },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        strokeCap = StrokeCap.Round,
      )
    }
  }
}

@Composable
private fun QuickLocationTile(
  label: String,
  icon: ImageVector,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag(testTag),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CategoryTile(
  info: CategoryStorageInfo,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("category_card_${info.category.name}"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = categoryIcon(info.category),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            stringResource(
              R.string.browse_category_meta,
              info.itemCount,
              ByteFormatter.format(info.totalBytes),
            ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DirectoryListingContent(
  uiState: BrowseUiState,
  hasFab: Boolean,
  onItemClicked: (FileItem) -> Unit,
  onToggleSelection: (String) -> Unit,
  onRename: (FileItem) -> Unit,
  onCopy: (FileItem) -> Unit,
  onCut: (FileItem) -> Unit,
  onToggleFavorite: (FileItem) -> Unit,
  onShareItem: (FileItem) -> Unit,
  onShowProperties: (FileItem) -> Unit,
  onDelete: (FileItem) -> Unit,
  onAllFilesClick: () -> Unit,
  onAddSafClick: () -> Unit,
  onNavigateUp: () -> Unit,
) {
  val listBottomPadding = if (hasFab) 84.dp else 16.dp
  when {
    uiState.isLoading -> {
      Box(
        modifier = Modifier.fillMaxSize().testTag("browse_loading_indicator"),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    }
    uiState.error != null -> {
      DirectoryErrorCard(
        error = uiState.error,
        onAllFilesClick = onAllFilesClick,
        onAddSafClick = onAddSafClick,
        onNavigateUp = onNavigateUp,
      )
    }
    uiState.items.isEmpty() -> {
      Card(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("browse_empty_state"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(44.dp),
          )
          Text(
            text = stringResource(R.string.browse_empty_folder_title),
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = stringResource(R.string.browse_empty_folder_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    uiState.viewMode == ViewMode.LIST -> {
      LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("file_list_view"),
        contentPadding = PaddingValues(bottom = listBottomPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(uiState.items, key = { it.id }) { item ->
          val key = item.path ?: item.uriString
          FileItemListRow(
            item = item,
            isSelected = uiState.selectedIds.contains(item.id),
            isFavorite = uiState.favoriteKeys.contains(key),
            onClick = { onItemClicked(item) },
            onLongClick = { onToggleSelection(item.id) },
            onRename = { onRename(item) },
            onCopy = { onCopy(item) },
            onCut = { onCut(item) },
            onToggleFavorite = { onToggleFavorite(item) },
            onShare = { onShareItem(item) },
            onShowProperties = { onShowProperties(item) },
            onDelete = { onDelete(item) },
          )
        }
      }
    }
    else -> {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize().testTag("file_grid_view"),
        contentPadding = PaddingValues(bottom = listBottomPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(uiState.items, key = { it.id }) { item ->
          val key = item.path ?: item.uriString
          FileItemGridCard(
            item = item,
            isSelected = uiState.selectedIds.contains(item.id),
            isFavorite = uiState.favoriteKeys.contains(key),
            onClick = { onItemClicked(item) },
            onLongClick = { onToggleSelection(item.id) },
            onRename = { onRename(item) },
            onCopy = { onCopy(item) },
            onCut = { onCut(item) },
            onToggleFavorite = { onToggleFavorite(item) },
            onShare = { onShareItem(item) },
            onShowProperties = { onShowProperties(item) },
            onDelete = { onDelete(item) },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectoryErrorCard(
  error: DirectoryListingError,
  onAllFilesClick: () -> Unit,
  onAddSafClick: () -> Unit,
  onNavigateUp: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("browse_permission_denied_card"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
          text = stringResource(R.string.browse_inaccessible_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }

      val body =
        when (error) {
          is DirectoryListingError.PermissionDenied ->
            stringResource(R.string.browse_inaccessible_body, error.locationLabel)
          is DirectoryListingError.NotFound ->
            stringResource(R.string.browse_not_found_body, error.locationLabel)
          is DirectoryListingError.Generic -> error.message
        }
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (error is DirectoryListingError.PermissionDenied) {
          Button(onClick = onAllFilesClick) {
            Text(stringResource(R.string.perm_manage_all_files_btn))
          }
          OutlinedButton(onClick = onAddSafClick) {
            Icon(
              imageVector = Icons.Filled.CreateNewFolder,
              contentDescription = null,
              modifier = Modifier.padding(end = 6.dp),
            )
            Text(stringResource(R.string.perm_add_saf_folder_btn))
          }
        }
        TextButton(onClick = onNavigateUp) {
          Text(stringResource(R.string.browse_up_level))
        }
      }
    }
  }
}

private fun buildBreadcrumbsForLocation(
  location: BrowseLocation,
  localBreadcrumbs: List<LocalBreadcrumb>,
  dashboardLabel: String,
  onOpenDashboard: () -> Unit,
  onNavigateToLocalBreadcrumb: (String) -> Unit,
  onNavigateToSafBreadcrumb: (Int) -> Unit,
): List<BreadcrumbChipModel> {
  val root = BreadcrumbChipModel(label = dashboardLabel, onClick = onOpenDashboard)
  return when (location) {
    BrowseLocation.Dashboard -> listOf(root)
    is BrowseLocation.LocalDirectory ->
      listOf(root) +
        localBreadcrumbs.map { crumb ->
          BreadcrumbChipModel(
            label = crumb.label,
            onClick = { onNavigateToLocalBreadcrumb(crumb.path) },
          )
        }
    is BrowseLocation.Category ->
      listOf(root, BreadcrumbChipModel(label = location.label, onClick = {}))
    is BrowseLocation.SafTree ->
      listOf(root) +
        location.trail.mapIndexed { index, crumb ->
          BreadcrumbChipModel(
            label = crumb.label,
            onClick = { onNavigateToSafBreadcrumb(index) },
          )
        }
    is BrowseLocation.SearchResults ->
      listOf(root, BreadcrumbChipModel(label = "\"${location.query}\"", onClick = {}))
  }
}

@Composable
private fun categoryLabel(category: FileCategory): String =
  when (category) {
    FileCategory.IMAGES -> stringResource(R.string.browse_cat_images)
    FileCategory.VIDEOS -> stringResource(R.string.browse_cat_videos)
    FileCategory.AUDIO -> stringResource(R.string.browse_cat_audio)
    FileCategory.DOCUMENTS -> stringResource(R.string.browse_cat_documents)
    FileCategory.APKS -> stringResource(R.string.browse_cat_apks)
    FileCategory.DOWNLOADS -> stringResource(R.string.browse_cat_downloads)
    FileCategory.ARCHIVES,
    FileCategory.OTHER -> category.name
  }

private fun categoryIcon(category: FileCategory): ImageVector =
  when (category) {
    FileCategory.IMAGES -> Icons.Filled.Image
    FileCategory.VIDEOS -> Icons.Filled.VideoFile
    FileCategory.AUDIO -> Icons.Filled.AudioFile
    FileCategory.DOCUMENTS -> Icons.Filled.Description
    FileCategory.APKS -> Icons.Filled.Android
    FileCategory.DOWNLOADS -> Icons.Filled.Download
    FileCategory.ARCHIVES,
    FileCategory.OTHER -> Icons.Filled.FolderOpen
  }

private fun defaultEmptyCategories(): List<CategoryStorageInfo> =
  listOf(
    CategoryStorageInfo(FileCategory.IMAGES, 0, 0L),
    CategoryStorageInfo(FileCategory.VIDEOS, 0, 0L),
    CategoryStorageInfo(FileCategory.AUDIO, 0, 0L),
    CategoryStorageInfo(FileCategory.DOCUMENTS, 0, 0L),
    CategoryStorageInfo(FileCategory.APKS, 0, 0L),
    CategoryStorageInfo(FileCategory.DOWNLOADS, 0, 0L),
  )
