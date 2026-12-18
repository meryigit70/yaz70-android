package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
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
import com.example.ui.PinLockScreen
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

    // Block screenshots, screen recording, and Recents thumbnail previews.
    window.setFlags(
      WindowManager.LayoutParams.FLAG_SECURE,
      WindowManager.LayoutParams.FLAG_SECURE,
    )

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )

    // Restore HomeBridgeService silently in background if already enabled; unaffected by UI PIN lock.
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

        var isUnlocked by remember { mutableStateOf(false) }
        var hasPromptedNotifications by remember { mutableStateOf(false) }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
          ) { _ -> }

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

        // Automatically check GitHub Releases on launch (dialog renders only once unlocked).
        LaunchedEffect(Unit) {
          updateViewModel.checkOnAppStart(this@MainActivity)
        }

        // Ask Android 13+ notification permission once after first unlock if not yet granted.
        LaunchedEffect(isUnlocked) {
          if (
            isUnlocked &&
              !hasPromptedNotifications &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              ContextCompat.checkSelfPermission(
                this@MainActivity,
                Manifest.permission.POST_NOTIFICATIONS,
              ) != PackageManager.PERMISSION_GRANTED
          ) {
            hasPromptedNotifications = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }

          // If returning after granting unknown-app-sources permission and re-unlocking, launch installer.
          if (isUnlocked) {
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

        // Re-lock whenever the app moves to background.
        DisposableEffect(lifecycleOwner) {
          val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
              isUnlocked = false
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        if (!isUnlocked) {
          PinLockScreen(onUnlocked = { isUnlocked = true })
        } else {
          Yaz70MainScreen(
            bridgeState = bridgeState,
            updateState = updateState,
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
                onDownloadFinished = { apkFile ->
                  if (!triggerInstallOrRequestPermission(apkFile)) {
                    scope.launch {
                      snackbarHostState.showSnackbar(getString(R.string.error_launch_apk_installer))
                    }
                  }
                },
              )
            },
            onLaunchInstaller = { apkFile ->
              if (!triggerInstallOrRequestPermission(apkFile)) {
                scope.launch {
                  snackbarHostState.showSnackbar(getString(R.string.error_launch_apk_installer))
                }
              }
            },
            onDismissUpdateDialog = { updateViewModel.dismissDialog() },
          )
        }
      }
    }
  }

  private fun triggerInstallOrRequestPermission(apkFile: File): Boolean {
    return if (canInstallPackages()) {
      updateViewModel.markAwaitingInstallPermission(false)
      launchApkInstaller(apkFile)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      updateViewModel.markAwaitingInstallPermission(true)
      try {
        val intent =
          Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName"),
          )
        startActivity(intent)
        true
      } catch (_: ActivityNotFoundException) {
        try {
          startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
          true
        } catch (_: ActivityNotFoundException) {
          false
        }
      }
    } else {
      launchApkInstaller(apkFile)
    }
  }

  private fun canInstallPackages(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  private fun launchApkInstaller(apkFile: File): Boolean {
    return try {
      val installIntent = GitHubUpdateManager.createInstallApkIntent(this, apkFile)
      startActivity(installIntent)
      true
    } catch (_: Exception) {
      false
    }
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

  companion object {
    const val WEB_PANEL_URL = "https://yaz70.onrender.com"
  }
}
