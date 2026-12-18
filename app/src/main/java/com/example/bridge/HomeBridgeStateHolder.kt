package com.example.bridge

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeBridgeUiState(
  val isRunning: Boolean = false,
  val downloadedCount: Int = 0,
  val lastDownloadedFile: String? = null,
  val lastError: String? = null,
)

object HomeBridgeStateHolder {
  private const val PREFS_NAME = "yaz70_bridge_prefs"
  private const val KEY_BRIDGE_ENABLED = "home_bridge_enabled"

  private val _state = MutableStateFlow(HomeBridgeUiState())
  val state: StateFlow<HomeBridgeUiState> = _state.asStateFlow()

  fun isSavedEnabled(context: Context): Boolean {
    return context
      .applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_BRIDGE_ENABLED, false)
  }

  fun setSavedEnabled(context: Context, enabled: Boolean) {
    context
      .applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_BRIDGE_ENABLED, enabled)
      .apply()
  }

  fun markRunning() {
    _state.update { it.copy(isRunning = true, lastError = null) }
  }

  fun markStopped() {
    _state.update { it.copy(isRunning = false) }
  }

  fun recordDownload(fileName: String) {
    _state.update {
      it.copy(
        isRunning = true,
        downloadedCount = it.downloadedCount + 1,
        lastDownloadedFile = fileName,
        lastError = null,
      )
    }
  }

  fun recordError(message: String) {
    _state.update { it.copy(lastError = message) }
  }
}
