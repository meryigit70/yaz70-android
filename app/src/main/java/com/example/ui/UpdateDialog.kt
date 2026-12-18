package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.update.UpdateUiState
import java.io.File
import java.util.Locale

@Composable
fun UpdateAvailableDialog(
  updateState: UpdateUiState,
  onStartDownload: () -> Unit,
  onLaunchInstaller: (File) -> Unit,
  onDismiss: () -> Unit,
) {
  val release = updateState.availableRelease ?: return
  if (!updateState.showDialog) return

  AlertDialog(
    onDismissRequest = {
      if (!updateState.isDownloading) {
        onDismiss()
      }
    },
    modifier = Modifier.testTag("update_available_dialog"),
    shape = RoundedCornerShape(28.dp),
    containerColor = MaterialTheme.colorScheme.surface,
    icon = {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(52.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
          )
        }
      }
    },
    title = {
      Text(
        text = stringResource(R.string.update_dialog_title, release.tagName),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Version comparison pills
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = stringResource(R.string.update_current_version_label, BuildConfig.VERSION_NAME),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }

          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = stringResource(R.string.update_new_version_label, release.tagName),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }

        // Release notes box
        val notes =
          release.releaseNotes.ifBlank { stringResource(R.string.update_default_notes) }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp),
        ) {
          Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
          ) {
            Text(
              text = notes,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        // Download progress bar
        if (updateState.isDownloading) {
          Column(
            modifier = Modifier.fillMaxWidth().testTag("update_download_progress_section"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val progress = updateState.downloadProgress
            if (progress != null) {
              val percent = (progress * 100).toInt().coerceIn(0, 100)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.update_downloading_status, percent),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.primary,
                )
                if (updateState.totalBytes > 0L) {
                  Text(
                    text =
                      "${formatMegabytes(updateState.downloadedBytes)} / ${formatMegabytes(updateState.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              LinearProgressIndicator(
                progress = { progress },
                modifier =
                  Modifier.fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .testTag("update_progress_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
              )
            } else {
              Text(
                text = stringResource(R.string.update_downloading_indeterminate),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              LinearProgressIndicator(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .testTag("update_progress_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
              )
            }
          }
        }

        // Unknown sources permission hint
        if (updateState.awaitingInstallPermission && updateState.downloadedApkFile != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = stringResource(R.string.update_install_permission_hint),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        // Error message if download failed
        if (updateState.downloadError != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = updateState.downloadError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      val downloadedFile = updateState.downloadedApkFile
      Button(
        onClick = {
          if (downloadedFile != null && downloadedFile.exists()) {
            onLaunchInstaller(downloadedFile)
          } else {
            onStartDownload()
          }
        },
        enabled = !updateState.isDownloading,
        shape = RoundedCornerShape(12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.testTag("update_now_button"),
      ) {
        Icon(
          imageVector =
            if (downloadedFile != null && downloadedFile.exists()) {
              Icons.Rounded.InstallMobile
            } else {
              Icons.Rounded.Download
            },
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            if (downloadedFile != null && downloadedFile.exists()) {
              stringResource(R.string.update_action_install)
            } else {
              stringResource(R.string.update_action_now)
            },
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !updateState.isDownloading,
        modifier = Modifier.testTag("update_later_button"),
      ) {
        Text(text = stringResource(R.string.update_action_later))
      }
    },
  )
}

private fun formatMegabytes(bytes: Long): String {
  val mb = bytes.toDouble() / (1024.0 * 1024.0)
  return String.format(Locale.US, "%.1f MB", mb)
}
