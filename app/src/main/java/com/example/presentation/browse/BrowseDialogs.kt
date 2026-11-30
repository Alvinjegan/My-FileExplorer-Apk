package com.example.presentation.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.ByteFormatter
import com.example.domain.model.ClipboardMode
import com.example.domain.model.ConflictAction
import com.example.domain.model.FileClipboard
import com.example.domain.model.FileItem
import com.example.domain.model.FileOperationProgress
import com.example.domain.model.FileOperationType
import com.example.domain.model.PendingFileConflict
import com.example.storage.FilenameValidator

@Composable
fun CreateFolderDialog(
  onDismiss: () -> Unit,
  onCreate: (String) -> Unit,
) {
  var folderName by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(text = stringResource(R.string.dialog_create_folder_title)) },
    text = {
      OutlinedTextField(
        value = folderName,
        onValueChange = { folderName = it },
        label = { Text(stringResource(R.string.dialog_folder_name_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("create_folder_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onCreate(folderName) },
        enabled = folderName.isNotBlank(),
        modifier = Modifier.testTag("create_folder_confirm"),
      ) {
        Text(stringResource(R.string.dialog_create_btn))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
    modifier = Modifier.testTag("create_folder_dialog"),
  )
}

@Composable
fun RenameFileDialog(
  item: FileItem,
  onDismiss: () -> Unit,
  onConfirm: (newName: String, preserveExtensionIfOmitted: Boolean) -> Unit,
) {
  val hasExtension =
    !item.isDirectory && FilenameValidator.extensionPreservingDotfileCheck(item.name).isNotEmpty()
  var newName by remember(item.id) { mutableStateOf(item.name) }
  var preserveExtension by remember(item.id) { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(text = stringResource(R.string.dialog_rename_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text(stringResource(R.string.dialog_rename_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_input"),
        )
        if (hasExtension) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(R.string.dialog_rename_preserve_ext),
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Switch(
              checked = preserveExtension,
              onCheckedChange = { preserveExtension = it },
              modifier = Modifier.testTag("rename_preserve_ext_switch"),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(newName, preserveExtension) },
        enabled = newName.isNotBlank(),
        modifier = Modifier.testTag("rename_confirm"),
      ) {
        Text(stringResource(R.string.dialog_rename_btn))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
    modifier = Modifier.testTag("rename_dialog"),
  )
}

@Composable
fun DeleteConfirmationDialog(
  targets: List<FileItem>,
  defaultMoveToRecycleBin: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (moveToRecycleBin: Boolean) -> Unit,
) {
  var moveToRecycleBin by remember(targets) { mutableStateOf(defaultMoveToRecycleBin) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Filled.DeleteForever,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
      )
    },
    title = { Text(text = stringResource(R.string.dialog_delete_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val message =
          if (targets.size == 1) {
            stringResource(R.string.dialog_delete_body_single, targets.first().name)
          } else {
            stringResource(R.string.dialog_delete_body_multi, targets.size)
          }
        Text(text = message, style = MaterialTheme.typography.bodyMedium)

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = moveToRecycleBin,
            onCheckedChange = { moveToRecycleBin = it },
            modifier = Modifier.testTag("delete_recycle_toggle"),
          )
          Text(
            text = stringResource(R.string.dialog_delete_move_to_bin),
            style = MaterialTheme.typography.bodySmall,
          )
        }

        if (!moveToRecycleBin) {
          Text(
            text = stringResource(R.string.dialog_delete_permanent_warning),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(moveToRecycleBin) },
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (moveToRecycleBin) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.error
          ),
        modifier = Modifier.testTag("delete_confirm_button"),
      ) {
        Text(
          stringResource(
            if (moveToRecycleBin) R.string.dialog_delete_confirm_btn
            else R.string.dialog_delete_permanent_btn
          )
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
    modifier = Modifier.testTag("delete_confirm_dialog"),
  )
}

@Composable
fun OperationProgressDialog(
  progress: FileOperationProgress,
  onCancel: () -> Unit,
) {
  val titleRes =
    when (progress.operationType) {
      FileOperationType.COPY -> R.string.progress_copying
      FileOperationType.MOVE -> R.string.progress_moving
      else -> R.string.progress_deleting
    }

  AlertDialog(
    onDismissRequest = {},
    title = { Text(text = stringResource(titleRes)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = progress.currentItemName,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
          progress = { progress.fraction },
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              stringResource(
                R.string.progress_items_count,
                progress.processedItems,
                progress.totalItems,
              ),
            style = MaterialTheme.typography.labelSmall,
          )
          if (progress.totalBytes > 0L) {
            Text(
              text =
                "${ByteFormatter.format(progress.bytesProcessed)} / ${ByteFormatter.format(progress.totalBytes)}",
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag("cancel_operation_button"),
      ) {
        Text(stringResource(R.string.action_cancel))
      }
    },
    modifier = Modifier.testTag("operation_progress_dialog"),
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileConflictDialog(
  conflict: PendingFileConflict,
  onResolve: (ConflictAction, Boolean) -> Unit,
) {
  var applyToAll by remember(conflict) { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = { onResolve(ConflictAction.CANCEL, false) },
    icon = {
      Icon(
        imageVector = Icons.Filled.Warning,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.tertiary,
      )
    },
    title = { Text(text = stringResource(R.string.conflict_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.conflict_body, conflict.destinationName),
          style = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(
            checked = applyToAll,
            onCheckedChange = { applyToAll = it },
            modifier = Modifier.testTag("conflict_apply_all_checkbox"),
          )
          Text(
            text = stringResource(R.string.conflict_apply_all),
            style = MaterialTheme.typography.bodySmall,
          )
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onResolve(ConflictAction.RENAME, applyToAll) },
            modifier = Modifier.testTag("conflict_rename_btn"),
          ) {
            Text(stringResource(R.string.conflict_rename))
          }
          FilledTonalButton(
            onClick = { onResolve(ConflictAction.OVERWRITE, applyToAll) },
            modifier = Modifier.testTag("conflict_overwrite_btn"),
          ) {
            Text(stringResource(R.string.conflict_overwrite))
          }
          OutlinedButton(
            onClick = { onResolve(ConflictAction.SKIP, applyToAll) },
            modifier = Modifier.testTag("conflict_skip_btn"),
          ) {
            Text(stringResource(R.string.conflict_skip))
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = { onResolve(ConflictAction.CANCEL, false) }) {
        Text(stringResource(R.string.action_cancel))
      }
    },
    modifier = Modifier.testTag("conflict_dialog"),
  )
}

@Composable
fun ClipboardPasteBar(
  clipboard: FileClipboard,
  canPasteHere: Boolean,
  onPasteHere: () -> Unit,
  onClearClipboard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().testTag("clipboard_paste_bar"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.secondaryContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text =
          stringResource(
            if (clipboard.mode == ClipboardMode.COPY) R.string.clipboard_copying_count
            else R.string.clipboard_moving_count,
            clipboard.items.size,
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (canPasteHere) {
          FilledTonalButton(
            onClick = onPasteHere,
            modifier = Modifier.testTag("paste_here_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.ContentPaste,
              contentDescription = null,
              modifier = Modifier.padding(end = 6.dp),
            )
            Text(stringResource(R.string.action_paste))
          }
        }
        IconButton(
          onClick = onClearClipboard,
          modifier = Modifier.testTag("clear_clipboard_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = stringResource(R.string.action_clear),
          )
        }
      }
    }
  }
}
