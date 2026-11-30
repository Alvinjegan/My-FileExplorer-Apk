package com.example.presentation.media

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.FileOperationOutcome
import com.example.domain.model.SortOption
import com.example.presentation.browse.sortOptionLabel
import java.util.Locale

sealed interface MediaEffect {
  data class LaunchIntent(val intent: Intent) : MediaEffect

  data class ShowMessage(val message: String) : MediaEffect
}

fun formatMediaDeleteOutcome(
  outcome: FileOperationOutcome,
  moveToRecycleBin: Boolean,
  itemNoun: String,
): String =
  when (outcome) {
    is FileOperationOutcome.Success ->
      if (moveToRecycleBin) "Moved ${outcome.succeededCount} $itemNoun(s) to Recycle Bin"
      else "Deleted ${outcome.succeededCount} $itemNoun(s)"
    is FileOperationOutcome.Cancelled -> "Deletion cancelled"
    is FileOperationOutcome.InsufficientStorage ->
      "Insufficient storage: need ${ByteFormatter.format(outcome.requiredBytes)}, available ${ByteFormatter.format(outcome.availableBytes)}"
    is FileOperationOutcome.PermissionDenied -> "Permission denied for ${outcome.locationLabel}"
    is FileOperationOutcome.DuplicateExists -> "Item '${outcome.existingName}' already exists"
    is FileOperationOutcome.Error -> outcome.message
  }

fun formatMediaDuration(durationMs: Long): String {
  if (durationMs <= 0L) return "0:00"
  val totalSeconds = durationMs / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%d:%02d", minutes, seconds)
  }
}

@Composable
fun MediaTopHeader(
  title: String,
  searchQuery: String,
  sortOption: SortOption,
  onNavigateBack: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onSortSelected: (SortOption) -> Unit,
  onOpenStorageAccess: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSortMenu by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("media_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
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
            listOf(
              SortOption.DATE_DESC,
              SortOption.DATE_ASC,
              SortOption.NAME_ASC,
              SortOption.NAME_DESC,
              SortOption.SIZE_DESC,
              SortOption.SIZE_ASC,
            ).forEach { option ->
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

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      placeholder = {
        Text(
          text = stringResource(R.string.media_search_hint),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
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
      keyboardActions = KeyboardActions(onSearch = {}),
      shape = RoundedCornerShape(24.dp),
      modifier = Modifier.fillMaxWidth().testTag("media_search_input"),
    )
  }
}

@Composable
fun MediaSelectionTopBar(
  selectedCount: Int,
  allSelected: Boolean,
  onClearSelection: () -> Unit,
  onToggleSelectAll: () -> Unit,
  onShareSelected: () -> Unit,
  onFavoriteSelected: () -> Unit,
  onDeleteSelected: () -> Unit,
  modifier: Modifier = Modifier,
) {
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
          onClick = onShareSelected,
          modifier = Modifier.testTag("share_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.action_share),
          )
        }
        IconButton(
          onClick = onFavoriteSelected,
          modifier = Modifier.testTag("favorite_selected_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.StarOutline,
            contentDescription = stringResource(R.string.action_add_favorite),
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
      }
    }
  }
}

@Composable
fun MediaPermissionBanner(
  categoryLabel: String,
  onGrantMediaPermission: () -> Unit,
  onOpenAllFilesSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("media_permission_banner"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Warning,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Text(
          text = stringResource(R.string.media_permission_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
      Text(
        text = stringResource(R.string.media_permission_body, categoryLabel),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onGrantMediaPermission,
          modifier = Modifier.testTag("media_grant_permission_button"),
        ) {
          Text(stringResource(R.string.media_grant_permission))
        }
        OutlinedButton(
          onClick = onOpenAllFilesSettings,
          modifier = Modifier.testTag("media_all_files_settings_button"),
        ) {
          Text(stringResource(R.string.perm_manage_all_files_btn))
        }
      }
    }
  }
}

@Composable
fun MediaEmptyState(
  categoryLabel: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxSize().padding(24.dp).testTag("media_empty_state"),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.size(64.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.FolderOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(32.dp),
      )
    }
    Spacer(modifier = Modifier.size(12.dp))
    Text(
      text = stringResource(R.string.media_empty_title, categoryLabel),
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
    )
    Text(
      text = stringResource(R.string.media_empty_body),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(top = 4.dp),
    )
  }
}

@Composable
fun MediaLoadMoreFooter(
  isLoadingMore: Boolean,
  hasMore: Boolean,
  onLoadMore: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!hasMore && !isLoadingMore) return
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isLoadingMore) {
      CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
      Spacer(modifier = Modifier.width(8.dp))
    } else if (hasMore) {
      TextButton(
        onClick = onLoadMore,
        modifier = Modifier.testTag("media_load_more_button"),
      ) {
        Text(stringResource(R.string.media_load_more))
      }
    }
  }
}
