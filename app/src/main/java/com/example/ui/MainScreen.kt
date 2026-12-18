package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

enum class PrintServiceStatus {
  ENABLED,
  DISABLED,
  UNKNOWN,
}

@Composable
fun Yaz70MainScreen(
  serviceStatus: PrintServiceStatus,
  bridgeState: HomeBridgeUiState,
  updateState: UpdateUiState,
  showNotificationPrompt: Boolean,
  snackbarHostState: SnackbarHostState,
  onOpenPrintSettings: () -> Unit,
  onOpenWebPanel: () -> Unit,
  onToggleHomeBridge: (Boolean) -> Unit,
  onCheckForUpdates: () -> Unit,
  onStartUpdateDownload: () -> Unit,
  onLaunchInstaller: (File) -> Unit,
  onDismissUpdateDialog: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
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
      HeroHeaderSection()

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Spacer(modifier = Modifier.height(2.dp))

        // Dual Virtual Printers Summary Card
        VirtualPrintersCard(serviceStatus = serviceStatus)

        // Ev Yazıcı Köprüsü (Foreground Listener Switch Card)
        HomeBridgeControlCard(
          bridgeState = bridgeState,
          onToggleHomeBridge = onToggleHomeBridge,
        )

        // Primary Actions & GitHub Update Check
        ActionButtonsSection(
          isCheckingUpdates = updateState.isChecking,
          onOpenPrintSettings = onOpenPrintSettings,
          onOpenWebPanel = onOpenWebPanel,
          onCheckForUpdates = onCheckForUpdates,
        )

        // Optional Android 13+ Notification permission prompt
        AnimatedVisibility(visible = showNotificationPrompt) {
          NotificationPermissionBanner(onRequestPermission = onRequestNotificationPermission)
        }

        // 3-Step Turkish Quick Guide
        HowToUseCard()

        // Subtle version footer
        Text(
          text = stringResource(R.string.app_version_footer, BuildConfig.VERSION_NAME),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
      }
    }
  }
}

@Composable
private fun HeroHeaderSection() {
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
            radius = size.width * 0.42f,
            center = Offset(size.width * 0.92f, size.height * 0.14f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = size.width * 0.28f,
            center = Offset(size.width * 0.08f, size.height * 0.88f),
          )
        }
        .statusBarsPadding()
        .padding(horizontal = 24.dp, vertical = 26.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.White.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f)),
          modifier = Modifier.size(54.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.CloudUpload,
              contentDescription = stringResource(R.string.cd_cloud_printer_icon),
              tint = Color.White,
              modifier = Modifier.size(30.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.18f),
          ) {
            Text(
              text = stringResource(R.string.hero_badge),
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }

          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = Color.White,
          )
        }
      }

      Text(
        text = stringResource(R.string.hero_subtitle),
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.90f),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VirtualPrintersCard(serviceStatus: PrintServiceStatus) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("virtual_printer_info_card"),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = stringResource(R.string.printer_card_label),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      PrinterRowItem(
        icon = Icons.Rounded.School,
        title = stringResource(R.string.printer_display_name),
        badge = stringResource(R.string.printer_school_tag),
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      PrinterRowItem(
        icon = Icons.Rounded.Home,
        title = stringResource(R.string.printer_home_display_name),
        badge = stringResource(R.string.printer_home_tag),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SpecChip(
          icon = Icons.Outlined.Description,
          label = stringResource(R.string.printer_specs_a4),
        )
        SpecChip(
          icon = Icons.Rounded.Palette,
          label = stringResource(R.string.printer_specs_color),
        )
        SpecChip(
          icon = Icons.Rounded.Tune,
          label = stringResource(R.string.printer_specs_dpi),
        )
      }

      val (statusText, statusBg, statusTint) =
        when (serviceStatus) {
          PrintServiceStatus.ENABLED ->
            Triple(
              stringResource(R.string.status_service_enabled),
              StatusGreenContainer,
              StatusGreen,
            )
          PrintServiceStatus.DISABLED ->
            Triple(
              stringResource(R.string.status_service_disabled),
              MaterialTheme.colorScheme.surfaceVariant,
              MaterialTheme.colorScheme.onSurfaceVariant,
            )
          PrintServiceStatus.UNKNOWN ->
            Triple(
              stringResource(R.string.status_service_ready),
              MaterialTheme.colorScheme.surfaceVariant,
              MaterialTheme.colorScheme.primary,
            )
        }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = statusBg,
        modifier = Modifier.fillMaxWidth().testTag("service_status_banner"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector =
              if (serviceStatus == PrintServiceStatus.ENABLED) {
                Icons.Rounded.CheckCircle
              } else {
                Icons.Rounded.Settings
              },
            contentDescription = stringResource(R.string.cd_service_status_icon),
            tint = statusTint,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = statusTint,
          )
        }
      }
    }
  }
}

@Composable
private fun PrinterRowItem(
  icon: ImageVector,
  title: String,
  badge: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      modifier = Modifier.size(42.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = badge,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun HomeBridgeControlCard(
  bridgeState: HomeBridgeUiState,
  onToggleHomeBridge: (Boolean) -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("home_bridge_card"),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        width = if (bridgeState.isRunning) 1.5.dp else 1.dp,
        color =
          if (bridgeState.isRunning) {
            StatusGreen.copy(alpha = 0.65f)
          } else {
            MaterialTheme.colorScheme.outline
          },
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color =
            if (bridgeState.isRunning) {
              StatusGreenContainer
            } else {
              MaterialTheme.colorScheme.primaryContainer
            },
          modifier = Modifier.size(46.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Router,
              contentDescription = stringResource(R.string.cd_home_bridge_icon),
              tint =
                if (bridgeState.isRunning) {
                  StatusGreen
                } else {
                  MaterialTheme.colorScheme.primary
                },
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.bridge_switch_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Switch(
          checked = bridgeState.isRunning,
          onCheckedChange = onToggleHomeBridge,
          modifier = Modifier.testTag("home_bridge_switch"),
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = StatusGreen,
            ),
        )
      }

      Text(
        text = stringResource(R.string.bridge_card_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      val statusText =
        when {
          !bridgeState.isRunning -> stringResource(R.string.bridge_status_inactive)
          bridgeState.lastDownloadedFile != null ->
            stringResource(
              R.string.bridge_status_active_with_file,
              bridgeState.lastDownloadedFile,
              bridgeState.downloadedCount,
            )
          else -> stringResource(R.string.bridge_status_active)
        }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (bridgeState.isRunning) {
            StatusGreenContainer
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          },
        modifier = Modifier.fillMaxWidth().testTag("home_bridge_status_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(
                  if (bridgeState.isRunning) {
                    StatusGreen
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                  }
                )
          )
          Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color =
              if (bridgeState.isRunning) {
                StatusGreen
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }

      if (bridgeState.lastError != null) {
        Text(
          text = bridgeState.lastError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun SpecChip(icon: ImageVector, label: String) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun ActionButtonsSection(
  isCheckingUpdates: Boolean,
  onOpenPrintSettings: () -> Unit,
  onOpenWebPanel: () -> Unit,
  onCheckForUpdates: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Button(
      onClick = onOpenPrintSettings,
      modifier =
        Modifier.fillMaxWidth().height(56.dp).testTag("enable_print_service_button"),
      shape = RoundedCornerShape(16.dp),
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

    OutlinedButton(
      onClick = onOpenWebPanel,
      modifier = Modifier.fillMaxWidth().height(56.dp).testTag("open_web_panel_button"),
      shape = RoundedCornerShape(16.dp),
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

    FilledTonalButton(
      onClick = onCheckForUpdates,
      enabled = !isCheckingUpdates,
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("check_updates_button"),
      shape = RoundedCornerShape(16.dp),
      colors =
        ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
      if (isCheckingUpdates) {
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
          if (isCheckingUpdates) {
            stringResource(R.string.action_checking_updates)
          } else {
            stringResource(R.string.action_check_updates)
          },
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun NotificationPermissionBanner(onRequestPermission: () -> Unit) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("notification_permission_banner"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.NotificationsActive,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = stringResource(R.string.status_notification_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = onRequestPermission,
        modifier = Modifier.testTag("grant_notifications_button"),
      ) {
        Text(
          text = stringResource(R.string.action_enable_notifications),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
      }
    }
  }
}

@Composable
private fun HowToUseCard() {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("how_to_use_guide_card"),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(R.string.guide_section_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )

      GuideStepItem(
        stepNumber = "1",
        title = stringResource(R.string.guide_step_1_title),
        description = stringResource(R.string.guide_step_1_desc),
        showConnector = true,
      )

      GuideStepItem(
        stepNumber = "2",
        title = stringResource(R.string.guide_step_2_title),
        description = stringResource(R.string.guide_step_2_desc),
        showConnector = true,
      )

      GuideStepItem(
        stepNumber = "3",
        title = stringResource(R.string.guide_step_3_title),
        description = stringResource(R.string.guide_step_3_desc),
        showConnector = false,
      )
    }
  }
}

@Composable
private fun GuideStepItem(
  stepNumber: String,
  title: String,
  description: String,
  showConnector: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stepNumber,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onPrimary,
        )
      }
      if (showConnector) {
        Box(
          modifier =
            Modifier.padding(top = 6.dp)
              .width(2.dp)
              .height(38.dp)
              .background(MaterialTheme.colorScheme.outline)
        )
      }
    }

    Column(
      modifier = Modifier.weight(1f).padding(top = 2.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
