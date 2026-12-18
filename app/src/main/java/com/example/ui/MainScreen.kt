package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.bridge.HomeBridgeUiState
import com.example.ui.theme.CloudBlueBright
import com.example.ui.theme.CloudBlueDeep
import com.example.ui.theme.CloudBluePrimary
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.update.UpdateUiState
import java.io.File

@Composable
fun Yaz70MainScreen(
  bridgeState: HomeBridgeUiState,
  isSyncingHomeJobs: Boolean,
  updateState: UpdateUiState,
  snackbarHostState: SnackbarHostState,
  onOpenPrintSettings: () -> Unit,
  onOpenWebPanel: () -> Unit,
  onToggleHomeBridge: (Boolean) -> Unit,
  onSyncHomeJobsNow: () -> Unit,
  onCheckForUpdates: () -> Unit,
  onStartUpdateDownload: () -> Unit,
  onLaunchInstaller: (File) -> Unit,
  onDismissUpdateDialog: () -> Unit,
  modifier: Modifier = Modifier,
) {
  UpdateAvailableDialog(
    updateState = updateState,
    onStartDownload = onStartUpdateDownload,
    onLaunchInstaller = onLaunchInstaller,
    onDismiss = onDismissUpdateDialog,
  )

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding(),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MinimalHeaderSection()

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .widthIn(max = 520.dp)
            .padding(horizontal = 22.dp, vertical = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // 1. Yazıcı Servisini Etkinleştir
        Button(
          onClick = onOpenPrintSettings,
          modifier =
            Modifier.fillMaxWidth().height(58.dp).testTag("enable_print_service_button"),
          shape = RoundedCornerShape(18.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Print,
            contentDescription = stringResource(R.string.cd_printer_settings),
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = stringResource(R.string.action_enable_print_service),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
          )
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }

        // 2. Yazdırma Panelini Aç
        OutlinedButton(
          onClick = onOpenWebPanel,
          modifier = Modifier.fillMaxWidth().height(58.dp).testTag("open_web_panel_button"),
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.primary,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = stringResource(R.string.cd_open_panel),
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = stringResource(R.string.action_open_web_panel),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
          )
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
          )
        }

        // 3. Ev Yazıcı Köprüsü Switch
        HomeBridgeSwitchCard(
          isRunning = bridgeState.isRunning,
          onToggle = onToggleHomeBridge,
        )

        // 3b. Bekleyen Ev Belgelerini Şimdi Çek (compact test/sync button)
        OutlinedButton(
          onClick = onSyncHomeJobsNow,
          enabled = !isSyncingHomeJobs,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_home_jobs_now_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.primary,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
          if (isSyncingHomeJobs) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.CloudDownload,
              contentDescription = stringResource(R.string.cd_sync_home_jobs),
              modifier = Modifier.size(19.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text =
              if (isSyncingHomeJobs) {
                stringResource(R.string.action_syncing_home_jobs)
              } else {
                stringResource(R.string.action_sync_home_jobs_now)
              },
            style = MaterialTheme.typography.labelMedium,
          )
        }

        // 4. Güncellemeleri Denetle
        FilledTonalButton(
          onClick = onCheckForUpdates,
          enabled = !updateState.isChecking,
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag("check_updates_button"),
          shape = RoundedCornerShape(18.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
          if (updateState.isChecking) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.SystemUpdate,
              contentDescription = stringResource(R.string.cd_check_updates),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(21.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text =
              if (updateState.isChecking) {
                stringResource(R.string.action_checking_updates)
              } else {
                stringResource(R.string.action_check_updates)
              },
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 5. Version number only
        Text(
          text = stringResource(R.string.app_version_footer, BuildConfig.VERSION_NAME),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().testTag("app_version_text"),
        )
      }
    }
  }
}

@Composable
private fun MinimalHeaderSection() {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
        .drawBehind {
          drawRect(
            brush =
              Brush.linearGradient(
                colors = listOf(CloudBlueDeep, CloudBluePrimary, CloudBlueBright),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
              )
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = size.width * 0.40f,
            center = Offset(size.width * 0.92f, size.height * 0.16f),
          )
        }
        .statusBarsPadding()
        .padding(horizontal = 24.dp, vertical = 26.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
        modifier = Modifier.size(50.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.CloudUpload,
            contentDescription = stringResource(R.string.cd_cloud_printer_icon),
            tint = Color.White,
            modifier = Modifier.size(26.dp),
          )
        }
      }

      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        color = Color.White,
      )
    }
  }
}

@Composable
private fun HomeBridgeSwitchCard(
  isRunning: Boolean,
  onToggle: (Boolean) -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("home_bridge_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        width = if (isRunning) 1.5.dp else 1.dp,
        color =
          if (isRunning) {
            StatusGreen.copy(alpha = 0.65f)
          } else {
            MaterialTheme.colorScheme.outline
          },
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (isRunning) {
            StatusGreenContainer
          } else {
            MaterialTheme.colorScheme.primaryContainer
          },
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Router,
            contentDescription = stringResource(R.string.cd_home_bridge_icon),
            tint = if (isRunning) StatusGreen else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Text(
        text = stringResource(R.string.bridge_switch_label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )

      Switch(
        checked = isRunning,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag("home_bridge_switch"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = StatusGreen,
          ),
      )
    }
  }
}
