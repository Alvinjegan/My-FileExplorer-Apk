package com.example.presentation.browse

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.FileCategory
import com.example.domain.model.FileItem
import com.example.domain.model.SortOption
import com.example.domain.model.ViewMode
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun BrowseSearchAndToolbar(
  searchQuery: String,
  sortOption: SortOption,
  viewMode: ViewMode,
  onSearchQueryChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onToggleViewMode: () -> Unit,
  onOpenRecycleBin: () -> Unit,
  onOpenStorageAccess: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSortMenu by remember { mutableStateOf(false) }

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      placeholder = {
        Text(
          text = stringResource(R.string.browse_search_hint),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = {
        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
      },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(
            onClick = onClearSearch,
            modifier = Modifier.testTag("clear_search_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = stringResource(R.string.cd_clear_search),
            )
          }
        }
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
      shape = RoundedCornerShape(24.dp),
      modifier = Modifier.weight(1f).testTag("browse_search_input"),
    )

    IconButton(
      onClick = onToggleViewMode,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_view_mode_button"),
    ) {
      Icon(
        imageVector =
          if (viewMode == ViewMode.LIST) Icons.Filled.GridView
          else Icons.AutoMirrored.Filled.ViewList,
        contentDescription = stringResource(R.string.cd_toggle_view),
      )
    }

    Box {
      IconButton(
        onClick = { showSortMenu = true },
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sort_menu_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Sort,
          contentDescription = stringResource(R.string.cd_sort),
        )
      }
      DropdownMenu(
        expanded = showSortMenu,
        onDismissRequest = { showSortMenu = false },
      ) {
        SortOption.entries.forEach { option ->
          DropdownMenuItem(
            text = { Text(text = sortOptionLabel(option)) },
            trailingIcon = {
              if (option == sortOption) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            },
            onClick = {
              showSortMenu = false
              onSortSelected(option)
            },
            modifier = Modifier.testTag("sort_option_${option.name}"),
          )
        }
      }
    }

    IconButton(
      onClick = onOpenRecycleBin,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("open_recycle_bin_button"),
    ) {
      Icon(
        imageVector = Icons.Filled.DeleteSweep,
        contentDescription = stringResource(R.string.cd_recycle_bin),
      )
    }

    IconButton(
      onClick = onOpenStorageAccess,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("manage_access_button"),
    ) {
      Icon(
        imageVector = Icons.Filled.AdminPanelSettings,
        contentDescription = stringResource(R.string.cd_permissions),
      )
    }
  }
}

@Composable
fun SelectionActionBar(
  selectedCount: Int,
  allSelected: Boolean,
  onClearSelection: () -> Unit,
  onToggleSelectAll: () -> Unit,
  onCopySelected: () -> Unit,
  onCutSelected: () -> Unit,
  onShareSelected: () -> Unit,
  onDeleteSelected: () -> Unit,
  onRenameSelected: () -> Unit,
  onFavoriteSelected: () -> Unit,
  onPropertiesSelected: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showMoreMenu by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("selection_action_bar"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.primaryContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onClearSelection,
          modifier = Modifier.testTag("clear_selection_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.action_clear),
          )
        }
        Text(
          text = stringResource(R.string.browse_selected_count, selectedCount),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onToggleSelectAll,
          modifier = Modifier.testTag("select_all_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.SelectAll,
            contentDescription =
              stringResource(
                if (allSelected) R.string.action_deselect_all else R.string.action_select_all
              ),
          )
        }
        IconButton(
          onClick = onCopySelected,
          modifier = Modifier.testTag("copy_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = stringResource(R.string.action_copy),
          )
        }
        IconButton(
          onClick = onCutSelected,
          modifier = Modifier.testTag("cut_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCut,
            contentDescription = stringResource(R.string.action_cut),
          )
        }
        IconButton(
          onClick = onShareSelected,
          modifier = Modifier.testTag("share_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.action_share),
          )
        }
        IconButton(
          onClick = onDeleteSelected,
          modifier = Modifier.testTag("delete_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete),
          )
        }
        Box {
          IconButton(
            onClick = { showMoreMenu = true },
            modifier = Modifier.testTag("more_selection_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.action_more),
            )
          }
          DropdownMenu(
            expanded = showMoreMenu,
            onDismissRequest = { showMoreMenu = false },
          ) {
            if (selectedCount == 1) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.action_rename)) },
                leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                onClick = {
                  showMoreMenu = false
                  onRenameSelected()
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.action_properties)) },
                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                onClick = {
                  showMoreMenu = false
                  onPropertiesSelected()
                },
              )
            }
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_add_favorite)) },
              leadingIcon = { Icon(Icons.Filled.StarOutline, contentDescription = null) },
              onClick = {
                showMoreMenu = false
                onFavoriteSelected()
              },
            )
          }
        }
      }
    }
  }
}

data class BreadcrumbChipModel(
  val label: String,
  val onClick: () -> Unit,
)

@Composable
fun BreadcrumbBar(
  crumbs: List<BreadcrumbChipModel>,
  onNavigateUp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    IconButton(
      onClick = onNavigateUp,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("browse_up_button"),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = stringResource(R.string.browse_up_level),
      )
    }

    LazyRow(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      itemsIndexed(crumbs) { index, crumb ->
        val isLast = index == crumbs.lastIndex
        Surface(
          modifier =
            Modifier.clip(RoundedCornerShape(12.dp))
              .clickable(enabled = !isLast, onClick = crumb.onClick)
              .testTag("breadcrumb_$index"),
          color =
            if (isLast) MaterialTheme.colorScheme.secondaryContainer
            else Color.Transparent,
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(
            text = crumb.label,
            style =
              MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
              ),
            color =
              if (isLast) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
        if (!isLast) {
          Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemListRow(
  item: FileItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onToggleFavorite: () -> Unit,
  onShare: () -> Unit,
  onShowProperties: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showMenu by remember { mutableStateOf(false) }

  Card(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("file_item_${item.id}"),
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
      Box(contentAlignment = Alignment.BottomEnd) {
        FileThumbnailOrIcon(item = item, size = 44.dp)
        if (isSelected) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier =
              Modifier.size(18.dp)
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
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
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
          text = formatFileMetadata(item),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("file_menu_${item.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
          )
        }
        FileItemActionMenu(
          expanded = showMenu,
          item = item,
          isFavorite = isFavorite,
          onDismiss = { showMenu = false },
          onOpen = {
            showMenu = false
            onClick()
          },
          onRename = {
            showMenu = false
            onRename()
          },
          onCopy = {
            showMenu = false
            onCopy()
          },
          onCut = {
            showMenu = false
            onCut()
          },
          onShare = {
            showMenu = false
            onShare()
          },
          onToggleFavorite = {
            showMenu = false
            onToggleFavorite()
          },
          onProperties = {
            showMenu = false
            onShowProperties()
          },
          onDelete = {
            showMenu = false
            onDelete()
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemGridCard(
  item: FileItem,
  isSelected: Boolean,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onToggleFavorite: () -> Unit,
  onShare: () -> Unit,
  onShowProperties: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showMenu by remember { mutableStateOf(false) }

  Card(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .testTag("file_item_${item.id}"),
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
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(1.35f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
      ) {
        FileThumbnailOrIcon(item = item, size = 56.dp, fillBoundsForMedia = true)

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
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (item.isDirectory) {
                stringResource(R.string.browse_folder_items_count, item.childCount ?: 0)
              } else {
                ByteFormatter.format(item.sizeBytes)
              },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }

        Box {
          IconButton(
            onClick = { showMenu = true },
            modifier = Modifier.size(36.dp).testTag("file_menu_${item.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              modifier = Modifier.size(18.dp),
            )
          }
          FileItemActionMenu(
            expanded = showMenu,
            item = item,
            isFavorite = isFavorite,
            onDismiss = { showMenu = false },
            onOpen = {
              showMenu = false
              onClick()
            },
            onRename = {
              showMenu = false
              onRename()
            },
            onCopy = {
              showMenu = false
              onCopy()
            },
            onCut = {
              showMenu = false
              onCut()
            },
            onShare = {
              showMenu = false
              onShare()
            },
            onToggleFavorite = {
              showMenu = false
              onToggleFavorite()
            },
            onProperties = {
              showMenu = false
              onShowProperties()
            },
            onDelete = {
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
private fun FileItemActionMenu(
  expanded: Boolean,
  item: FileItem,
  isFavorite: Boolean,
  onDismiss: () -> Unit,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onShare: () -> Unit,
  onToggleFavorite: () -> Unit,
  onProperties: () -> Unit,
  onDelete: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_open)) },
      onClick = onOpen,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_rename)) },
      leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
      onClick = onRename,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_copy)) },
      leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
      onClick = onCopy,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_cut)) },
      leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null) },
      onClick = onCut,
    )
    if (!item.isDirectory) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.action_share)) },
        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
        onClick = onShare,
      )
    }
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
          imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
          contentDescription = null,
        )
      },
      onClick = onToggleFavorite,
    )
    DropdownMenuItem(
      text = { Text(stringResource(R.string.action_properties)) },
      leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
      onClick = onProperties,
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
      onClick = onDelete,
    )
  }
}

@Composable
fun FileThumbnailOrIcon(
  item: FileItem,
  size: Dp,
  fillBoundsForMedia: Boolean = false,
) {
  val isMediaVisual =
    !item.isDirectory &&
      (item.category == FileCategory.IMAGES || item.category == FileCategory.VIDEOS)

  if (isMediaVisual) {
    val modelData: Any =
      if (!item.path.isNullOrBlank()) File(item.path) else Uri.parse(item.uriString)
    val context = LocalContext.current
    AsyncImage(
      model =
        ImageRequest.Builder(context)
          .data(modelData)
          .crossfade(true)
          .build(),
      contentDescription = item.name,
      contentScale = ContentScale.Crop,
      modifier =
        if (fillBoundsForMedia) {
          Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(10.dp))
        } else {
          Modifier.size(size).clip(RoundedCornerShape(10.dp))
        },
    )
  } else {
    val (icon, tint) = iconAndTintFor(item)
    Box(
      modifier =
        Modifier.size(size)
          .clip(RoundedCornerShape(10.dp))
          .background(tint.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = item.name,
        tint = tint,
        modifier = Modifier.size(size * 0.56f),
      )
    }
  }
}

@Composable
private fun iconAndTintFor(item: FileItem): Pair<ImageVector, Color> {
  if (item.isDirectory) {
    return Icons.Filled.Folder to MaterialTheme.colorScheme.primary
  }
  if (item.isEncrypted) {
    return Icons.Filled.Lock to MaterialTheme.colorScheme.tertiary
  }
  return when (item.category) {
    FileCategory.IMAGES -> Icons.Filled.Image to MaterialTheme.colorScheme.primary
    FileCategory.VIDEOS -> Icons.Filled.VideoFile to MaterialTheme.colorScheme.secondary
    FileCategory.AUDIO -> Icons.Filled.AudioFile to MaterialTheme.colorScheme.tertiary
    FileCategory.DOCUMENTS -> Icons.Filled.Description to MaterialTheme.colorScheme.primary
    FileCategory.APKS -> Icons.Filled.Android to MaterialTheme.colorScheme.secondary
    FileCategory.ARCHIVES -> Icons.Filled.FolderZip to MaterialTheme.colorScheme.tertiary
    FileCategory.DOWNLOADS,
    FileCategory.OTHER ->
      Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }
}

@Composable
fun FilePropertiesDialog(
  item: FileItem,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(text = stringResource(R.string.properties_title)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PropertyRow(label = stringResource(R.string.prop_name), value = item.name)
        PropertyRow(
          label = stringResource(R.string.prop_type),
          value = if (item.isDirectory) "Directory" else item.category.name.lowercase().replaceFirstChar { it.uppercase() },
        )
        PropertyRow(label = stringResource(R.string.prop_mime), value = item.mimeType)
        PropertyRow(
          label = stringResource(R.string.prop_size),
          value =
            if (item.isDirectory) "${item.childCount ?: 0} items"
            else "${ByteFormatter.format(item.sizeBytes)} (${item.sizeBytes} B)",
        )
        item.createdAtEpochMs?.takeIf { it > 0L }?.let { created ->
          PropertyRow(
            label = stringResource(R.string.prop_created),
            value = formatTimestamp(created),
          )
        }
        PropertyRow(
          label = stringResource(R.string.prop_modified),
          value = formatTimestamp(item.lastModifiedEpochMs),
        )
        PropertyRow(
          label = stringResource(R.string.prop_location),
          value = item.path ?: item.uriString,
        )
        PropertyRow(
          label = stringResource(R.string.prop_permissions),
          value =
            when {
              item.canRead && item.canWrite -> stringResource(R.string.prop_perm_rw)
              item.canRead -> stringResource(R.string.prop_perm_ro)
              else -> stringResource(R.string.prop_perm_restricted)
            },
        )
        PropertyRow(
          label = stringResource(R.string.prop_hidden),
          value = stringResource(if (item.isHidden) R.string.prop_yes else R.string.prop_no),
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(text = stringResource(R.string.prop_close))
      }
    },
    modifier = Modifier.testTag("file_properties_dialog"),
  )
}

@Composable
private fun PropertyRow(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun sortOptionLabel(option: SortOption): String =
  when (option) {
    SortOption.NAME_ASC -> stringResource(R.string.sort_name_asc)
    SortOption.NAME_DESC -> stringResource(R.string.sort_name_desc)
    SortOption.SIZE_DESC -> stringResource(R.string.sort_size_desc)
    SortOption.SIZE_ASC -> stringResource(R.string.sort_size_asc)
    SortOption.DATE_DESC -> stringResource(R.string.sort_date_desc)
    SortOption.DATE_ASC -> stringResource(R.string.sort_date_asc)
    SortOption.TYPE_ASC -> stringResource(R.string.sort_type_asc)
    SortOption.TYPE_DESC -> stringResource(R.string.sort_type_desc)
  }

@Composable
fun formatFileMetadata(item: FileItem): String {
  val sizeOrCount =
    if (item.isDirectory) {
      stringResource(R.string.browse_folder_items_count, item.childCount ?: 0)
    } else {
      ByteFormatter.format(item.sizeBytes)
    }
  val dateStr = formatTimestamp(item.lastModifiedEpochMs)
  return if (dateStr.isNotEmpty()) "$sizeOrCount • $dateStr" else sizeOrCount
}

fun formatTimestamp(epochMs: Long): String {
  if (epochMs <= 0L) return ""
  return runCatching {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMs))
  }.getOrDefault("")
}
