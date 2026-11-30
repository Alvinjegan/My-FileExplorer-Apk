package com.example.presentation.media

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.ApkInstallStatus
import com.example.domain.model.ApkMediaItem
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.presentation.browse.DeleteConfirmationDialog
import com.example.presentation.browse.OperationProgressDialog
import com.example.presentation.browse.formatTimestamp
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ApksScreen(
  uiState: ApksUiState,
  effects: SharedFlow<MediaEffect>,
  onNavigateBack: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onRefresh: () -> Unit,
  onLoadMore: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onApkClick: (ApkMediaItem) -> Unit,
  onRequestInstall: (ApkMediaItem) -> Unit,
  onConfirmInstallWarning: () -> Unit,
  onOpenUnknownSourcesSettings: () -> Unit,
  onDismissInstallDialogs: () -> Unit,
  onToggleSelection: (String) -> Unit,
  onToggleSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onToggleFavorite: (FileItem) -> Unit,
  onFavoriteSelected: () -> Unit,
  onShareItem: (FileItem) -> Unit,
  onShareSelected: () -> Unit,
  onRequestDeleteItem: (FileItem) -> Unit,
  onRequestDeleteSelected: () -> Unit,
  onDismissDelete: () -> Unit,
  onConfirmDelete: (Boolean) -> Unit,
  onRuntimePermissionsResult: (Map<String, Boolean>) -> Unit,
  onGetManageAllFilesIntent: () -> Intent,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }

  BackHandler(enabled = uiState.isSelectionMode) { onClearSelection() }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) onRefresh()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(effects) {
    effects.collect { effect ->
      when (effect) {
        is MediaEffect.LaunchIntent -> {
          try {
            context.startActivity(effect.intent)
          } catch (_: ActivityNotFoundException) {
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "APK"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to launch package installer")
          }
        }
        is MediaEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
      }
    }
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = onRuntimePermissionsResult,
    )

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("apks_screen"),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
          MediaSelectionTopBar(
            selectedCount = uiState.selectedIds.size,
            allSelected = uiState.allSelected,
            onClearSelection = onClearSelection,
            onToggleSelectAll = onToggleSelectAll,
            onShareSelected = onShareSelected,
            onFavoriteSelected = onFavoriteSelected,
            onDeleteSelected = onRequestDeleteSelected,
          )
        } else {
          MediaTopHeader(
            title = stringResource(R.string.browse_cat_apks),
            searchQuery = uiState.searchQuery,
            sortOption = uiState.sortOption,
            onNavigateBack = onNavigateBack,
            onSearchQueryChange = onSearchQueryChange,
            onClearSearch = onClearSearch,
            onSortSelected = onSortSelected,
            onOpenStorageAccess = onOpenStorageAccess,
          )
        }

        when {
          uiState.isLoading && uiState.items.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(modifier = Modifier.testTag("media_loading_indicator"))
            }
          }
          uiState.permissionDenied -> {
            MediaPermissionBanner(
              categoryLabel = stringResource(R.string.browse_cat_apks),
              onGrantMediaPermission = {
                permissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
              },
              onOpenAllFilesSettings = {
                runCatching { context.startActivity(onGetManageAllFilesIntent()) }
              },
            )
          }
          uiState.items.isEmpty() -> {
            MediaEmptyState(categoryLabel = stringResource(R.string.browse_cat_apks))
          }
          else -> {
            val listState = rememberLazyListState()
            LaunchedEffect(listState, uiState.hasMore, uiState.isLoadingMore) {
              snapshotFlow {
                val info = listState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible to info.totalItemsCount
              }
                .distinctUntilChanged()
                .collect { (lastVisible, totalCount) ->
                  if (totalCount > 0 && lastVisible >= totalCount - 6 && uiState.hasMore && !uiState.isLoadingMore) {
                    onLoadMore()
                  }
                }
            }

            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(bottom = 16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxSize().testTag("apks_list"),
            ) {
              items(items = uiState.items, key = { it.file.id }) { apk ->
                val key = apk.file.path ?: apk.file.uriString
                ApkRowCard(
                  item = apk,
                  isSelected = uiState.selectedIds.contains(apk.file.id),
                  isFavorite = uiState.favoriteKeys.contains(key),
                  onClick = { onApkClick(apk) },
                  onLongClick = { onToggleSelection(apk.file.id) },
                  onInstall = { onRequestInstall(apk) },
                  onShare = { onShareItem(apk.file) },
                  onToggleFavorite = { onToggleFavorite(apk.file) },
                  onDelete = { onRequestDeleteItem(apk.file) },
                )
              }

              if (uiState.hasMore || uiState.isLoadingMore) {
                item {
                  MediaLoadMoreFooter(
                    isLoadingMore = uiState.isLoadingMore,
                    hasMore = uiState.hasMore,
                    onLoadMore = onLoadMore,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  uiState.pendingInstallWarningItem?.let { warningItem ->
    AlertDialog(
      onDismissRequest = onDismissInstallDialogs,
      icon = {
        Icon(
          imageVector = Icons.Filled.Warning,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.tertiary,
        )
      },
      title = { Text(stringResource(R.string.apk_warning_title)) },
      text = {
        Text(
          stringResource(
            R.string.apk_warning_body,
            warningItem.packageName ?: warningItem.file.name,
          )
        )
      },
      confirmButton = {
        Button(
          onClick = onConfirmInstallWarning,
          modifier = Modifier.testTag("apk_warning_continue_btn"),
        ) {
          Text(stringResource(R.string.apk_warning_continue))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissInstallDialogs) {
          Text(stringResource(R.string.action_cancel))
        }
      },
      modifier = Modifier.testTag("apk_install_warning_dialog"),
    )
  }

  if (uiState.needsUnknownSourcesPermission) {
    AlertDialog(
      onDismissRequest = onDismissInstallDialogs,
      icon = {
        Icon(
          imageVector = Icons.Filled.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = { Text(stringResource(R.string.apk_warning_title)) },
      text = { Text(stringResource(R.string.apk_unknown_sources_needed)) },
      confirmButton = {
        Button(
          onClick = onOpenUnknownSourcesSettings,
          modifier = Modifier.testTag("apk_open_settings_btn"),
        ) {
          Text(stringResource(R.string.apk_open_unknown_sources))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissInstallDialogs) {
          Text(stringResource(R.string.action_cancel))
        }
      },
      modifier = Modifier.testTag("apk_unknown_sources_dialog"),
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
    OperationProgressDialog(progress = progress, onCancel = {})
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ApkRowCard(
  item: ApkMediaItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onInstall: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("apk_item_${item.file.id}"),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.surface
      ),
    border =
      if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
      else null,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.secondaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Android,
            contentDescription = item.file.name,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(28.dp),
          )
          if (isSelected) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier =
                Modifier.align(Alignment.BottomEnd)
                  .size(18.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(MaterialTheme.colorScheme.surface),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = item.appLabel?.takeIf { it.isNotBlank() } ?: item.file.name,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isFavorite) {
              Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp),
              )
            }
          }

          Text(
            text =
              item.packageName?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.apk_unknown_pkg),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          val meta =
            listOfNotNull(
              item.file.name.takeIf { !item.appLabel.isNullOrBlank() && item.appLabel != item.file.name },
              item.versionName?.let { "v$it" },
              ByteFormatter.format(item.file.sizeBytes),
              formatTimestamp(item.file.lastModifiedEpochMs).takeIf { it.isNotEmpty() },
            ).joinToString(" • ")
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Box {
          IconButton(
            onClick = { showMenu = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("apk_menu_${item.file.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
            )
          }
          DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.apk_install)) },
              leadingIcon = { Icon(Icons.Filled.Android, contentDescription = null) },
              onClick = {
                showMenu = false
                onInstall()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_share)) },
              leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
              onClick = {
                showMenu = false
                onShare()
              },
            )
            DropdownMenuItem(
              text = {
                Text(
                  stringResource(
                    if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite
                  )
                )
              },
              leadingIcon = {
                Icon(
                  if (isFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
                  contentDescription = null,
                )
              },
              onClick = {
                showMenu = false
                onToggleFavorite()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              leadingIcon = {
                Icon(
                  Icons.Filled.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = {
                showMenu = false
                onDelete()
              },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        ApkStatusBadge(
          status = item.installStatus,
          modifier =
            Modifier.semantics(mergeDescendants = true) {}
              .testTag("apk_status_badge_${item.file.id}"),
        )
        FilledTonalButton(
          onClick = onInstall,
          modifier = Modifier.testTag("apk_install_btn_${item.file.id}"),
        ) {
          Text(stringResource(R.string.apk_install))
        }
      }
    }
  }
}

@Composable
private fun ApkStatusBadge(
  status: ApkInstallStatus,
  modifier: Modifier = Modifier,
) {
  val (labelRes, containerColor, contentColor) =
    when (status) {
      ApkInstallStatus.NOT_INSTALLED ->
        Triple(
          R.string.apk_status_not_installed,
          MaterialTheme.colorScheme.surfaceVariant,
          MaterialTheme.colorScheme.onSurfaceVariant,
        )
      ApkInstallStatus.INSTALLED_SAME_VERSION ->
        Triple(
          R.string.apk_status_installed,
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.onPrimaryContainer,
        )
      ApkInstallStatus.UPDATE_AVAILABLE ->
        Triple(
          R.string.apk_status_update,
          MaterialTheme.colorScheme.tertiaryContainer,
          MaterialTheme.colorScheme.onTertiaryContainer,
        )
      ApkInstallStatus.OLDER_VERSION ->
        Triple(
          R.string.apk_status_older,
          MaterialTheme.colorScheme.errorContainer,
          MaterialTheme.colorScheme.onErrorContainer,
        )
      ApkInstallStatus.UNKNOWN ->
        Triple(
          R.string.apk_status_unknown,
          MaterialTheme.colorScheme.surfaceVariant,
          MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = containerColor,
  ) {
    Text(
      text = stringResource(labelRes),
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
