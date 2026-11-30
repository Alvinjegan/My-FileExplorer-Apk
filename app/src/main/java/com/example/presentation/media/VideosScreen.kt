package com.example.presentation.media

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.domain.model.VideoMediaItem
import com.example.presentation.browse.DeleteConfirmationDialog
import com.example.presentation.browse.OperationProgressDialog
import com.example.presentation.browse.formatTimestamp
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun VideosScreen(
  uiState: VideosUiState,
  effects: SharedFlow<MediaEffect>,
  loadThumbnail: suspend (FileItem) -> Bitmap?,
  onNavigateBack: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onRefresh: () -> Unit,
  onLoadMore: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onVideoClick: (VideoMediaItem) -> Unit,
  onOpenWithChooser: (FileItem) -> Unit,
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
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "video"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to open video")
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
    modifier = modifier.fillMaxSize().testTag("videos_screen"),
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
            title = stringResource(R.string.browse_cat_videos),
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
              categoryLabel = stringResource(R.string.browse_cat_videos),
              onGrantMediaPermission = {
                permissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
              },
              onOpenAllFilesSettings = {
                runCatching { context.startActivity(onGetManageAllFilesIntent()) }
              },
            )
          }
          uiState.items.isEmpty() -> {
            MediaEmptyState(categoryLabel = stringResource(R.string.browse_cat_videos))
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
              modifier = Modifier.fillMaxSize().testTag("videos_list"),
            ) {
              items(items = uiState.items, key = { it.file.id }) { video ->
                val key = video.file.path ?: video.file.uriString
                VideoRowCard(
                  item = video,
                  isSelected = uiState.selectedIds.contains(video.file.id),
                  isFavorite = uiState.favoriteKeys.contains(key),
                  loadThumbnail = loadThumbnail,
                  onClick = { onVideoClick(video) },
                  onLongClick = { onToggleSelection(video.file.id) },
                  onOpenWith = { onOpenWithChooser(video.file) },
                  onShare = { onShareItem(video.file) },
                  onToggleFavorite = { onToggleFavorite(video.file) },
                  onDelete = { onRequestDeleteItem(video.file) },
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
private fun VideoRowCard(
  item: VideoMediaItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  loadThumbnail: suspend (FileItem) -> Bitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val thumbnail by
    produceState<Bitmap?>(initialValue = null, key1 = item.file.id) {
      value = loadThumbnail(item.file)
    }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("video_item_${item.file.id}"),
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
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(width = 88.dp, height = 58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        val bmp = thumbnail
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.VideoFile,
            contentDescription = item.file.name,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(28.dp),
          )
        }

        if (isSelected) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier =
              Modifier.align(Alignment.TopStart)
                .padding(4.dp)
                .size(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surface),
          )
        }

        if (item.durationMs > 0L) {
          Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
          ) {
            Text(
              text = formatMediaDuration(item.durationMs),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = item.file.name,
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
        val meta =
          listOfNotNull(
            formatMediaDuration(item.durationMs).takeIf { item.durationMs > 0L },
            item.resolutionLabel.takeIf { it.isNotEmpty() },
            ByteFormatter.format(item.file.sizeBytes),
            formatTimestamp(item.file.lastModifiedEpochMs).takeIf { it.isNotEmpty() },
          ).joinToString(" • ")
        Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("video_menu_${item.file.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
          )
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_open)) },
            leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
            onClick = {
              showMenu = false
              onClick()
            },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_open_with)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            onClick = {
              showMenu = false
              onOpenWith()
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
  }
}
