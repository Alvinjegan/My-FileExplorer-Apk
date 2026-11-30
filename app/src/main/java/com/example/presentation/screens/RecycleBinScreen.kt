package com.example.presentation.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.RecycleBinItem
import com.example.presentation.browse.formatTimestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
  uiState: RecycleBinUiState,
  messages: Flow<String> = emptyFlow(),
  onRestoreItem: (RecycleBinItem) -> Unit,
  onRequestPermanentDelete: (RecycleBinItem) -> Unit,
  onDismissPermanentDelete: () -> Unit,
  onConfirmPermanentDelete: () -> Unit,
  onRequestEmptyBin: () -> Unit,
  onDismissEmptyBin: () -> Unit,
  onConfirmEmptyBin: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(messages) {
    messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
  }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("recycle_bin_screen"),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text(text = stringResource(R.string.module_recycle_bin)) },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
            )
          }
        },
        actions = {
          if (uiState.items.isNotEmpty()) {
            TextButton(
              onClick = onRequestEmptyBin,
              enabled = !uiState.isWorking,
              modifier = Modifier.testTag("empty_recycle_bin_button"),
            ) {
              Text(
                text = stringResource(R.string.recycle_bin_empty_action),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      if (uiState.isWorking) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      if (uiState.items.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(24.dp).testTag("recycle_bin_empty_state"),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteSweep,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(48.dp),
            )
            Text(
              text = stringResource(R.string.recycle_bin_empty_title),
              style = MaterialTheme.typography.titleLarge,
              textAlign = TextAlign.Center,
            )
            Text(
              text = stringResource(R.string.recycle_bin_empty_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("recycle_bin_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          items(uiState.items, key = { it.id }) { item ->
            Card(
              modifier =
                Modifier.widthIn(max = 720.dp)
                  .fillMaxWidth()
                  .testTag("recycle_item_${item.originalName}"),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector =
                    if (item.isDirectory) Icons.Filled.Folder
                    else Icons.AutoMirrored.Filled.InsertDriveFile,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = item.originalName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${ByteFormatter.format(item.sizeBytes)} • ${formatTimestamp(item.deletedAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = stringResource(R.string.recycle_bin_original_path, item.originalUriOrPath),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onRestoreItem(item) },
                  enabled = !uiState.isWorking,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .testTag("restore_item_${item.originalName}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = stringResource(R.string.action_restore),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
                IconButton(
                  onClick = { onRequestPermanentDelete(item) },
                  enabled = !uiState.isWorking,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .testTag("perm_delete_item_${item.originalName}"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = stringResource(R.string.dialog_delete_permanent_btn),
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (uiState.pendingPermanentDeleteTargets.isNotEmpty()) {
    val target = uiState.pendingPermanentDeleteTargets.first()
    AlertDialog(
      onDismissRequest = onDismissPermanentDelete,
      title = { Text(stringResource(R.string.dialog_delete_permanent_btn)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(stringResource(R.string.dialog_delete_body_single, target.originalName))
          Text(
            text = stringResource(R.string.dialog_delete_permanent_warning),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = onConfirmPermanentDelete,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_perm_delete_button"),
        ) {
          Text(stringResource(R.string.dialog_delete_permanent_btn))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissPermanentDelete) {
          Text(stringResource(R.string.action_cancel))
        }
      },
      modifier = Modifier.testTag("perm_delete_confirm_dialog"),
    )
  }

  if (uiState.showEmptyBinConfirmation) {
    AlertDialog(
      onDismissRequest = onDismissEmptyBin,
      title = { Text(stringResource(R.string.recycle_bin_empty_confirm_title)) },
      text = {
        Text(stringResource(R.string.recycle_bin_empty_confirm_body, uiState.items.size))
      },
      confirmButton = {
        Button(
          onClick = onConfirmEmptyBin,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_empty_bin_button"),
        ) {
          Text(stringResource(R.string.recycle_bin_empty_action))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissEmptyBin) {
          Text(stringResource(R.string.action_cancel))
        }
      },
      modifier = Modifier.testTag("empty_bin_confirm_dialog"),
    )
  }
}
