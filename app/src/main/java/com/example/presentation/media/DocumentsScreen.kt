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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.DocumentFilter
import com.example.domain.model.DocumentMediaItem
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.presentation.browse.DeleteConfirmationDialog
import com.example.presentation.browse.OperationProgressDialog
import com.example.presentation.browse.formatTimestamp
import com.example.storage.StorageAccessState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

@Composable
fun DocumentsScreen(
  uiState: DocumentsUiState,
  effects: SharedFlow<MediaEffect>,
  onNavigateBack: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  onRefresh: () -> Unit,
  onLoadMore: () -> Unit,
  onFilterSelected: (DocumentFilter) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onDocumentClick: (DocumentMediaItem) -> Unit,
  onOpenWithChooser: (FileItem) -> Unit,
  onDismissNoViewerPrompt: () -> Unit,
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
            snackbarHostState.showSnackbar(context.getString(R.string.browse_no_app_to_open, "document"))
          } catch (t: Throwable) {
            snackbarHostState.showSnackbar(t.message ?: "Unable to open document")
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
    modifier = modifier.fillMaxSize().testTag("documents_screen"),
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
            title = stringResource(R.string.browse_cat_documents),
            searchQuery = uiState.searchQuery,
            sortOption = uiState.sortOption,
            onNavigateBack = onNavigateBack,
            onSearchQueryChange = onSearchQueryChange,
            onClearSearch = onClearSearch,
            onSortSelected = onSortSelected,
            onOpenStorageAccess = onOpenStorageAccess,
          )
        }

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("document_filter_row"),
        ) {
          items(DocumentFilter.entries) { filter ->
            FilterChip(
              selected = uiState.selectedFilter == filter,
              onClick = { onFilterSelected(filter) },
              label = { Text(documentFilterLabel(filter)) },
              modifier = Modifier.testTag("doc_filter_${filter.name}"),
            )
          }
        }

        when {
          uiState.isLoading && uiState.items.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(modifier = Modifier.testTag("media_loading_indicator"))
            }
          }
          uiState.permissionDenied -> {
            MediaPermissionBanner(
              categoryLabel = stringResource(R.string.browse_cat_documents),
              onGrantMediaPermission = {
                permissionLauncher.launch(StorageAccessState.requiredRuntimePermissionsForApi())
              },
              onOpenAllFilesSettings = {
                runCatching { context.startActivity(onGetManageAllFilesIntent()) }
              },
            )
          }
          uiState.items.isEmpty() -> {
            MediaEmptyState(categoryLabel = stringResource(R.string.browse_cat_documents))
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
              modifier = Modifier.fillMaxSize().testTag("documents_list"),
            ) {
              items(items = uiState.items, key = { it.file.id }) { doc ->
                val key = doc.file.path ?: doc.file.uriString
                DocumentRowCard(
                  item = doc,
                  isSelected = uiState.selectedIds.contains(doc.file.id),
                  isFavorite = uiState.favoriteKeys.contains(key),
                  onClick = { onDocumentClick(doc) },
                  onLongClick = { onToggleSelection(doc.file.id) },
                  onOpenWith = { onOpenWithChooser(doc.file) },
                  onShare = { onShareItem(doc.file) },
                  onToggleFavorite = { onToggleFavorite(doc.file) },
                  onDelete = { onRequestDeleteItem(doc.file) },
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

  uiState.noViewerPromptItem?.let { missingViewerFile ->
    AlertDialog(
      onDismissRequest = onDismissNoViewerPrompt,
      icon = {
        Icon(
          imageVector = Icons.Filled.Description,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = { Text(stringResource(R.string.browse_no_app_to_open, missingViewerFile.name)) },
      text = { Text(stringResource(R.string.doc_no_viewer_body, missingViewerFile.name)) },
      confirmButton = {
        Button(
          onClick = { onOpenWithChooser(missingViewerFile) },
          modifier = Modifier.testTag("doc_open_with_button"),
        ) {
          Text(stringResource(R.string.action_open_with))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissNoViewerPrompt) {
          Text(stringResource(R.string.action_cancel))
        }
      },
      modifier = Modifier.testTag("doc_no_viewer_dialog"),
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
private fun DocumentRowCard(
  item: DocumentMediaItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDelete: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val extBadge = item.extension.ifBlank { "DOC" }.uppercase(Locale.US)
  val (badgeBg, badgeFg) =
    when (item.filterGroup) {
      DocumentFilter.PDF -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
      DocumentFilter.WORD -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
      DocumentFilter.SPREADSHEET -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
      DocumentFilter.PRESENTATION -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
      DocumentFilter.TEXT,
      DocumentFilter.ALL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("document_item_${item.file.id}"),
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
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = extBadge.take(4),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = badgeFg,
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
            extBadge,
            ByteFormatter.format(item.file.sizeBytes),
            formatTimestamp(item.file.lastModifiedEpochMs).takeIf { it.isNotEmpty() },
          ).joinToString(" • ")
        Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("document_menu_${item.file.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
          )
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_open)) },
            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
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

@Composable
private fun documentFilterLabel(filter: DocumentFilter): String =
  when (filter) {
    DocumentFilter.ALL -> stringResource(R.string.doc_filter_all)
    DocumentFilter.PDF -> stringResource(R.string.doc_filter_pdf)
    DocumentFilter.WORD -> stringResource(R.string.doc_filter_word)
    DocumentFilter.SPREADSHEET -> stringResource(R.string.doc_filter_spreadsheet)
    DocumentFilter.PRESENTATION -> stringResource(R.string.doc_filter_presentation)
    DocumentFilter.TEXT -> stringResource(R.string.doc_filter_text)
  }
