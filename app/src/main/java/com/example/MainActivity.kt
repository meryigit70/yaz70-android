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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.PrintServiceStatus
import com.example.ui.Yaz70MainScreen
import com.example.ui.theme.Yaz70Theme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )

    setContent {
      Yaz70Theme {
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current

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

        DisposableEffect(lifecycleOwner) {
          val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
              serviceStatus = checkPrintServiceStatus(this@MainActivity)
              hasNotificationPermission = isNotificationPermissionGranted(this@MainActivity)
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        Yaz70MainScreen(
          serviceStatus = serviceStatus,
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
          onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
        )
      }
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
