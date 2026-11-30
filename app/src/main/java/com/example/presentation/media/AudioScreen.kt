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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import com.example.domain.model.AudioMediaItem
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.media.AudioPlaybackState
import com.example.presentation.browse.DeleteConfirmationDialog
import com.example.presentation.browse.OperationProgressDialog
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun AudioScreen(
  uiState: AudioUiState,
  playbackState: AudioPlaybackState,
  effects: SharedFlow<MediaEffect>,
  onNavigateBack: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onRefresh: () -> Unit,
  onLoadMore: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onTrackClick: (AudioMediaItem) -> Unit,
  onToggleTrackPlay: (AudioMediaItem) -> Unit,
  onToggleActivePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onStopPlayback: () -> Unit,
  onOpenExternalPlayer: (AudioMediaItem) -> Unit,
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
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "audio"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to open audio")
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
    modifier = modifier.fillMaxSize().testTag("audio_screen"),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    bottomBar = {
      playbackState.activeTrack?.let { activeTrack ->
        AudioPlayerBar(
          track = activeTrack,
          playbackState = playbackState,
          onTogglePlayPause = onToggleActivePlayPause,
          onSeekTo = onSeekTo,
          onStop = onStopPlayback,
        )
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
            title = stringResource(R.string.browse_cat_audio),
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
              categoryLabel = stringResource(R.string.browse_cat_audio),
              onGrantMediaPermission = {
                permissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
              },
              onOpenAllFilesSettings = {
                runCatching { context.startActivity(onGetManageAllFilesIntent()) }
              },
            )
          }
          uiState.items.isEmpty() -> {
            MediaEmptyState(categoryLabel = stringResource(R.string.browse_cat_audio))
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
              modifier = Modifier.fillMaxSize().testTag("audio_list"),
            ) {
              items(items = uiState.items, key = { it.file.id }) { track ->
                val key = track.file.path ?: track.file.uriString
                val isActive = playbackState.activeTrack?.file?.id == track.file.id
                AudioTrackCard(
                  item = track,
                  isActive = isActive,
                  isPlaying = isActive && playbackState.isPlaying,
                  isSelected = uiState.selectedIds.contains(track.file.id),
                  isFavorite = uiState.favoriteKeys.contains(key),
                  onClick = { onTrackClick(track) },
                  onLongClick = { onToggleSelection(track.file.id) },
                  onPlayPauseClick = { onToggleTrackPlay(track) },
                  onOpenExternal = { onOpenExternalPlayer(track) },
                  onShare = { onShareItem(track.file) },
                  onToggleFavorite = { onToggleFavorite(track.file) },
                  onDelete = { onRequestDeleteItem(track.file) },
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
private fun AudioTrackCard(
  item: AudioMediaItem,
  isActive: Boolean,
  isPlaying: Boolean,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val context = LocalContext.current

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("audio_item_${item.file.id}"),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.cardColors(
        containerColor =
          when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            isActive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.surface
          }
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
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        if (!item.albumArtUri.isNullOrBlank()) {
          AsyncImage(
            model = ImageRequest.Builder(context).data(Uri.parse(item.albumArtUri)).crossfade(true).build(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.AudioFile,
            contentDescription = item.title,
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(26.dp),
          )
        }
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
            text = item.title,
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

        val artistLabel = item.artist?.takeIf { it.isNotBlank() } ?: stringResource(R.string.audio_unknown_artist)
        val albumLabel = item.album?.takeIf { it.isNotBlank() }
        val artistAlbum = if (albumLabel != null) "$artistLabel • $albumLabel" else artistLabel
        Text(
          text = artistAlbum,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        val meta =
          listOfNotNull(
            formatMediaDuration(item.durationMs).takeIf { item.durationMs > 0L },
            ByteFormatter.format(item.file.sizeBytes),
          ).joinToString(" • ")
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }

      FilledTonalIconButton(
        onClick = onPlayPauseClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_row_play_${item.file.id}"),
      ) {
        Icon(
          imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
          contentDescription =
            stringResource(if (isPlaying) R.string.audio_pause else R.string.audio_play),
        )
      }

      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_menu_${item.file.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
          )
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.audio_open_external)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            onClick = {
              showMenu = false
              onOpenExternal()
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

@Composable
private fun AudioPlayerBar(
  track: AudioMediaItem,
  playbackState: AudioPlaybackState,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onStop: () -> Unit,
) {
  val totalMs = playbackState.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
  var isDragging by remember { mutableStateOf(false) }
  var sliderPosMs by remember(track.file.id) { mutableFloatStateOf(0f) }
  val displayedPosMs =
    if (isDragging) sliderPosMs.toLong()
    else playbackState.positionMs.coerceIn(0L, totalMs)

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("audio_player_bar"),
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              playbackState.errorMessage
                ?: (track.artist?.takeIf { it.isNotBlank() } ?: stringResource(R.string.audio_unknown_artist)),
            style = MaterialTheme.typography.labelSmall,
            color =
              if (playbackState.errorMessage != null) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          FilledTonalIconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_play_pause_button"),
          ) {
            Icon(
              imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription =
                stringResource(if (playbackState.isPlaying) R.string.audio_pause else R.string.audio_play),
            )
          }
          IconButton(
            onClick = onStop,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_stop_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = stringResource(R.string.audio_stop),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Slider(
          value = displayedPosMs.toFloat(),
          onValueChange = { value ->
            isDragging = true
            sliderPosMs = value
          },
          onValueChangeFinished = {
            val target = sliderPosMs.toLong()
            isDragging = false
            onSeekTo(target)
          },
          valueRange = 0f..totalMs.toFloat(),
          modifier = Modifier.weight(1f).testTag("audio_seek_slider"),
        )
        Text(
          text = "${formatMediaDuration(displayedPosMs)} / ${formatMediaDuration(totalMs)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("audio_position_text"),
        )
      }
    }
  }
}
