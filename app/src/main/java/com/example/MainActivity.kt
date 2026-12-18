package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bridge.HomeBridgeService
import com.example.bridge.HomeBridgeStateHolder
import com.example.ui.PrintServiceStatus
import com.example.ui.Yaz70MainScreen
import com.example.ui.theme.Yaz70Theme
import com.example.update.GitHubUpdateManager
import com.example.update.UpdateViewModel
import java.io.File
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val updateViewModel: UpdateViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )

    // Restore HomeBridgeService if the user previously left it enabled.
    if (HomeBridgeStateHolder.isSavedEnabled(this) && !HomeBridgeStateHolder.state.value.isRunning) {
      if (hasLegacyStoragePermissionIfNeeded()) {
        HomeBridgeService.start(this)
      }
    }

    setContent {
      Yaz70Theme {
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current

        val bridgeState by HomeBridgeStateHolder.state.collectAsStateWithLifecycle()
        val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

        var serviceStatus by remember { mutableStateOf(checkPrintServiceStatus(this)) }
        var hasNotificationPermission by remember {
          mutableStateOf(isNotificationPermissionGranted(this))
        }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
          ) { granted ->
            hasNotificationPermission = granted
          }

        val legacyStoragePermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
          ) { granted ->
            if (granted) {
              HomeBridgeService.start(this@MainActivity)
            } else {
              scope.launch {
                snackbarHostState.showSnackbar(getString(R.string.bridge_storage_permission_required))
              }
            }
          }

        // Automatically check GitHub Releases on app launch.
        LaunchedEffect(Unit) {
          updateViewModel.checkOnAppStart(this@MainActivity)
        }

        DisposableEffect(lifecycleOwner) {
          val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
              serviceStatus = checkPrintServiceStatus(this@MainActivity)
              hasNotificationPermission = isNotificationPermissionGranted(this@MainActivity)

              // If user just returned from granting unknown-app-sources permission, resume install.
              val currentUpdate = updateViewModel.uiState.value
              val readyApk = currentUpdate.downloadedApkFile
              if (
                currentUpdate.awaitingInstallPermission &&
                  readyApk != null &&
                  readyApk.exists() &&
                  canInstallPackages()
              ) {
                updateViewModel.markAwaitingInstallPermission(false)
                launchApkInstaller(readyApk)
              }
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        Yaz70MainScreen(
          serviceStatus = serviceStatus,
          bridgeState = bridgeState,
          updateState = updateState,
          showNotificationPrompt =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission,
          snackbarHostState = snackbarHostState,
          onOpenPrintSettings = {
            if (!openAndroidPrintSettings()) {
              scope.launch {
                snackbarHostState.showSnackbar(getString(R.string.error_open_print_settings))
              }
            }
          },
          onOpenWebPanel = {
            if (!openWebPanel()) {
              scope.launch {
                snackbarHostState.showSnackbar(getString(R.string.error_open_web_panel))
              }
            }
          },
          onToggleHomeBridge = { enabled ->
            if (enabled) {
              if (hasLegacyStoragePermissionIfNeeded()) {
                HomeBridgeService.start(this@MainActivity)
              } else {
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
              }
            } else {
              HomeBridgeStateHolder.setSavedEnabled(this@MainActivity, false)
              HomeBridgeService.stop(this@MainActivity)
            }
          },
          onCheckForUpdates = {
            updateViewModel.checkForUpdates(
              context = this@MainActivity,
              isManual = true,
              onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
          },
          onStartUpdateDownload = {
            updateViewModel.startDownload(
              context = this@MainActivity,
              onDownloadFinished = { apkFile -> triggerInstallOrRequestPermission(apkFile) },
            )
          },
          onLaunchInstaller = { apkFile ->
            triggerInstallOrRequestPermission(apkFile)
          },
          onDismissUpdateDialog = { updateViewModel.dismissDialog() },
          onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
        )
      }
    }
  }

  private fun triggerInstallOrRequestPermission(apkFile: File) {
    if (canInstallPackages()) {
      updateViewModel.markAwaitingInstallPermission(false)
      launchApkInstaller(apkFile)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      updateViewModel.markAwaitingInstallPermission(true)
      val intent =
        Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:$packageName"),
        )
      runCatching { startActivity(intent) }
    }
  }

  private fun canInstallPackages(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  private fun launchApkInstaller(apkFile: File) {
    val installIntent = GitHubUpdateManager.createInstallApkIntent(this, apkFile)
    runCatching { startActivity(installIntent) }
  }

  private fun hasLegacyStoragePermissionIfNeeded(): Boolean {
    return if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
      ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun openAndroidPrintSettings(): Boolean {
    return try {
      startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
      true
    } catch (_: ActivityNotFoundException) {
      try {
        startActivity(Intent(Settings.ACTION_SETTINGS))
        true
      } catch (_: ActivityNotFoundException) {
        false
      }
    }
  }

  private fun openWebPanel(): Boolean {
    return try {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WEB_PANEL_URL))
      startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      false
    }
  }

  private fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun checkPrintServiceStatus(context: Context): PrintServiceStatus {
    return runCatching {
      val enabledServices =
        Settings.Secure.getString(context.contentResolver, "enabled_print_services")
          ?: return PrintServiceStatus.UNKNOWN
      val expectedPrefix = "${context.packageName}/"
      if (enabledServices.contains(expectedPrefix) || enabledServices.contains("Yaz70PrintService")) {
        PrintServiceStatus.ENABLED
      } else {
        PrintServiceStatus.DISABLED
      }
    }.getOrDefault(PrintServiceStatus.UNKNOWN)
  }

  companion object {
    const val WEB_PANEL_URL = "https://yaz70.onrender.com"
  }
}
