package com.example.presentation.media

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.FileItem
import com.example.domain.model.ImageMediaItem
import com.example.domain.model.SortOption
import com.example.presentation.browse.DeleteConfirmationDialog
import com.example.presentation.browse.OperationProgressDialog
import com.example.presentation.browse.formatTimestamp
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ImagesScreen(
  uiState: ImagesUiState,
  effects: SharedFlow<MediaEffect>,
  onNavigateBack: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onRefresh: () -> Unit,
  onLoadMore: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onImageClick: (ImageMediaItem) -> Unit,
  onCloseViewer: () -> Unit,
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

  BackHandler(enabled = uiState.viewerImage != null || uiState.isSelectionMode) {
    when {
      uiState.viewerImage != null -> onCloseViewer()
      uiState.isSelectionMode -> onClearSelection()
    }
  }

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
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "image"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to open image")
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

  Box(modifier = modifier.fillMaxSize().testTag("images_screen")) {
    Scaffold(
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
          modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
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
              title = stringResource(R.string.browse_cat_images),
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
                categoryLabel = stringResource(R.string.browse_cat_images),
                onGrantMediaPermission = {
                  permissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
                },
                onOpenAllFilesSettings = {
                  runCatching { context.startActivity(onGetManageAllFilesIntent()) }
                },
              )
            }
            uiState.items.isEmpty() -> {
              MediaEmptyState(categoryLabel = stringResource(R.string.browse_cat_images))
            }
            else -> {
              val gridState = rememberLazyGridState()
              LaunchedEffect(gridState, uiState.hasMore, uiState.isLoadingMore) {
                snapshotFlow {
                  val info = gridState.layoutInfo
                  val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                  lastVisible to info.totalItemsCount
                }
                  .distinctUntilChanged()
                  .collect { (lastVisible, totalCount) ->
                    if (totalCount > 0 && lastVisible >= totalCount - 8 && uiState.hasMore && !uiState.isLoadingMore) {
                      onLoadMore()
                    }
                  }
              }

              LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 136.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().testTag("images_grid"),
              ) {
                items(items = uiState.items, key = { it.file.id }) { image ->
                  val key = image.file.path ?: image.file.uriString
                  ImageGridCard(
                    item = image,
                    isSelected = uiState.selectedIds.contains(image.file.id),
                    isFavorite = uiState.favoriteKeys.contains(key),
                    onClick = { onImageClick(image) },
                    onLongClick = { onToggleSelection(image.file.id) },
                    onShare = { onShareItem(image.file) },
                    onToggleFavorite = { onToggleFavorite(image.file) },
                    onDelete = { onRequestDeleteItem(image.file) },
                  )
                }

                if (uiState.hasMore || uiState.isLoadingMore) {
                  item(span = { GridItemSpan(maxLineSpan) }) {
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

    uiState.viewerImage?.let { viewerItem ->
      val key = viewerItem.file.path ?: viewerItem.file.uriString
      ImageViewerOverlay(
        item = viewerItem,
        isFavorite = uiState.favoriteKeys.contains(key),
        onClose = onCloseViewer,
        onShare = { onShareItem(viewerItem.file) },
        onToggleFavorite = { onToggleFavorite(viewerItem.file) },
        onDelete = { onRequestDeleteItem(viewerItem.file) },
      )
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
private fun ImageGridCard(
  item: ImageMediaItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val modelData: Any =
    if (!item.file.path.isNullOrBlank()) File(item.file.path) else Uri.parse(item.file.uriString)

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("image_item_${item.file.id}"),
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
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(1.1f)
            .background(MaterialTheme.colorScheme.surfaceVariant),
      ) {
        AsyncImage(
          model = ImageRequest.Builder(context).data(modelData).crossfade(true).build(),
          contentDescription = item.file.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )

        if (isSelected) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier =
              Modifier.align(Alignment.TopStart)
                .padding(6.dp)
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface),
          )
        }

        if (isFavorite) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),
          )
        }

        if (item.dimensionsLabel.isNotEmpty()) {
          Surface(
            color = Color.Black.copy(alpha = 0.6f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
          ) {
            Text(
              text = item.dimensionsLabel,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.file.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val dateStr = formatTimestamp(item.file.lastModifiedEpochMs)
          val meta =
            if (dateStr.isNotEmpty()) "${ByteFormatter.format(item.file.sizeBytes)} • $dateStr"
            else ByteFormatter.format(item.file.sizeBytes)
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Box {
          IconButton(
            onClick = { showMenu = true },
            modifier = Modifier.size(36.dp).testTag("image_menu_${item.file.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              modifier = Modifier.size(18.dp),
            )
          }
          DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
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
}

@Composable
private fun ImageViewerOverlay(
  item: ImageMediaItem,
  isFavorite: Boolean,
  onClose: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current
  val modelData: Any =
    if (!item.file.path.isNullOrBlank()) File(item.file.path) else Uri.parse(item.file.uriString)
  var scale by remember(item.file.id) { mutableFloatStateOf(1f) }
  var offsetX by remember(item.file.id) { mutableFloatStateOf(0f) }
  var offsetY by remember(item.file.id) { mutableFloatStateOf(0f) }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("image_viewer_overlay"),
    color = Color.Black,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          IconButton(
            onClick = onClose,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_close"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = stringResource(R.string.viewer_close),
              tint = Color.White,
            )
          }
          Column(modifier = Modifier.padding(end = 8.dp)) {
            Text(
              text = item.file.name,
              style = MaterialTheme.typography.titleMedium,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val details =
              listOfNotNull(
                item.dimensionsLabel.takeIf { it.isNotEmpty() },
                ByteFormatter.format(item.file.sizeBytes),
                formatTimestamp(item.file.lastModifiedEpochMs).takeIf { it.isNotEmpty() },
              ).joinToString(" • ")
            Text(
              text = details,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.78f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_favorite"),
          ) {
            Icon(
              imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
              contentDescription =
                stringResource(
                  if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite
                ),
              tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else Color.White,
            )
          }
          IconButton(
            onClick = onShare,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_share"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = stringResource(R.string.action_share),
              tint = Color.White,
            )
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_delete"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = stringResource(R.string.action_delete),
              tint = Color.White,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .pointerInput(item.file.id) {
              detectTransformGestures { _, pan, zoom, _ ->
                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                scale = nextScale
                if (nextScale > 1f) {
                  offsetX += pan.x
                  offsetY += pan.y
                } else {
                  offsetX = 0f
                  offsetY = 0f
                }
              }
            }
            .pointerInput(item.file.id) {
              detectTapGestures(
                onDoubleTap = {
                  if (scale > 1.2f) {
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                  } else {
                    scale = 2.5f
                  }
                }
              )
            },
        contentAlignment = Alignment.Center,
      ) {
        AsyncImage(
          model = ImageRequest.Builder(context).data(modelData).crossfade(true).build(),
          contentDescription = item.file.name,
          contentScale = ContentScale.Fit,
          modifier =
            Modifier.fillMaxSize().graphicsLayer(
              scaleX = scale,
              scaleY = scale,
              translationX = offsetX,
              translationY = offsetY,
            ),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = Color.White.copy(alpha = 0.14f),
          shape = RoundedCornerShape(24.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              onClick = {
                scale = (scale - 0.5f).coerceIn(1f, 5f)
                if (scale == 1f) {
                  offsetX = 0f
                  offsetY = 0f
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_zoom_out"),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = stringResource(R.string.viewer_zoom_out),
                tint = Color.White,
              )
            }
            Text(
              text = "${(scale * 100f).roundToInt()}%",
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
              modifier = Modifier.testTag("viewer_zoom_label"),
            )
            IconButton(
              onClick = { scale = (scale + 0.5f).coerceIn(1f, 5f) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_zoom_in"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.viewer_zoom_in),
                tint = Color.White,
              )
            }
            IconButton(
              onClick = {
                scale = 1f
                offsetX = 0f
                offsetY = 0f
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_zoom_reset"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.viewer_zoom_reset),
                tint = Color.White,
              )
            }
          }
        }
      }
    }
  }
}
