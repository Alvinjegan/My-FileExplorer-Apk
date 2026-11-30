package com.example.presentation.browse

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.storage.MediaAccessLevel
import com.example.storage.SafDirectoryGrant
import com.example.storage.StorageAccessState

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BrowseAccessScreen(
  uiState: BrowseAccessUiState,
  onRefreshPermissions: () -> Unit,
  onRuntimePermissionsResult: (Map<String, Boolean>) -> Unit,
  onSafTreeSelected: (android.net.Uri?) -> Unit,
  onRevokeSafTree: (String) -> Unit,
  onDismissRationale: () -> Unit,
  onDismissRevocationWarning: () -> Unit,
  onGetManageAllFilesIntent: () -> Intent,
  onGetAppSettingsIntent: () -> Intent,
  onNavigateBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        onRefreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

  val access = uiState.accessState

  val content: @Composable (Modifier) -> Unit = { listModifier ->
    LazyColumn(
      modifier = listModifier.fillMaxSize().testTag("browse_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
    item {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = stringResource(R.string.browse_phase_title),
          style = MaterialTheme.typography.headlineMedium,
        )
        Text(
          text = stringResource(R.string.browse_phase_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      AnimatedVisibility(visible = access.revocationWarning != null) {
        access.revocationWarning?.let { warning ->
          Card(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("revocation_warning_card"),
            colors =
              CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Filled.Warning,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text = warning,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              TextButton(onClick = onDismissRevocationWarning) {
                Text(text = stringResource(R.string.perm_dismiss))
              }
            }
          }
        }
      }
    }

    item {
      AnimatedVisibility(visible = uiState.showDeniedRationale) {
        Card(
          modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("denied_rationale_card"),
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
            ),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.perm_denied_rationale_title),
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = stringResource(R.string.perm_denied_rationale_body),
              style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = { context.startActivity(onGetAppSettingsIntent()) },
                modifier = Modifier.testTag("open_app_settings_button"),
              ) {
                Text(text = stringResource(R.string.perm_open_app_settings_btn))
              }
              TextButton(onClick = onDismissRationale) {
                Text(text = stringResource(R.string.perm_dismiss))
              }
            }
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("all_files_access_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.AdminPanelSettings,
              contentDescription = null,
              tint =
                if (access.hasAllFilesAccess) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.perm_all_files_title),
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  if (access.hasAllFilesAccess) stringResource(R.string.perm_all_files_granted)
                  else stringResource(R.string.perm_all_files_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Button(
            onClick = { context.startActivity(onGetManageAllFilesIntent()) },
            modifier = Modifier.testTag("manage_all_files_button"),
          ) {
            Text(text = stringResource(R.string.perm_manage_all_files_btn))
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("mediastore_access_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.PermMedia,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.perm_media_title),
                style = MaterialTheme.typography.titleMedium,
              )
              val summaryText =
                when (access.mediaAccessLevel) {
                  MediaAccessLevel.FULL ->
                    stringResource(
                      R.string.perm_media_full,
                      access.mediaStoreSummary.imageCount,
                      access.mediaStoreSummary.videoCount,
                      access.mediaStoreSummary.audioCount,
                    )
                  MediaAccessLevel.PARTIAL_VISUAL_ONLY ->
                    stringResource(
                      R.string.perm_media_partial,
                      access.mediaStoreSummary.imageCount,
                      access.mediaStoreSummary.videoCount,
                    )
                  MediaAccessLevel.DENIED -> stringResource(R.string.perm_media_denied)
                }
              Text(
                text = summaryText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = {
                mediaPermissionLauncher.launch(
                  StorageAccessState.requiredRuntimePermissionsForApi()
                )
              },
              modifier = Modifier.testTag("grant_media_button"),
            ) {
              Text(text = stringResource(R.string.perm_grant_media_btn))
            }

            OutlinedButton(
              onClick = { safTreeLauncher.launch(null) },
              modifier = Modifier.testTag("add_saf_folder_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.CreateNewFolder,
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
              )
              Text(text = stringResource(R.string.perm_add_saf_folder_btn))
            }
          }
        }
      }
    }

    item {
      Text(
        text = stringResource(R.string.perm_saf_folders_title, access.persistedSafGrants.size),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
      )
    }

    if (access.persistedSafGrants.isEmpty()) {
      item {
        Card(
          modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("saf_empty_card"),
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
        ) {
          Text(
            text = stringResource(R.string.perm_saf_folders_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(access.persistedSafGrants, key = { it.uriString }) { grant ->
        SafGrantItemCard(
          grant = grant,
          onRevoke = { onRevokeSafTree(grant.uriString) },
          modifier = Modifier.widthIn(max = 720.dp),
        )
      }
    }
    }
  }

  if (onNavigateBack != null) {
    Scaffold(
      modifier = modifier.fillMaxSize(),
      topBar = {
        TopAppBar(
          title = { Text(text = stringResource(R.string.browse_phase_title)) },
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
        )
      },
    ) { innerPadding ->
      content(Modifier.padding(innerPadding))
    }
  } else {
    content(modifier)
  }
}

@Composable
private fun SafGrantItemCard(
  grant: SafDirectoryGrant,
  onRevoke: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("saf_grant_card"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column {
          Text(text = grant.displayName, style = MaterialTheme.typography.titleMedium)
          Text(
            text =
              if (grant.isWritable) stringResource(R.string.perm_saf_writable)
              else stringResource(R.string.perm_saf_readonly),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }
      TextButton(onClick = onRevoke) {
        Text(text = stringResource(R.string.perm_saf_revoke))
      }
    }
  }
}
