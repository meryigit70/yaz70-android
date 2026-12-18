package com.example.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdateUiState(
  val isChecking: Boolean = false,
  val availableRelease: GitHubReleaseInfo? = null,
  val showDialog: Boolean = false,
  val isDownloading: Boolean = false,
  val downloadProgress: Float? = null,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val downloadedApkFile: File? = null,
  val downloadError: String? = null,
  val awaitingInstallPermission: Boolean = false,
)

class UpdateViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(UpdateUiState())
  val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

  private var hasPerformedStartupCheck = false
  private var downloadJob: Job? = null

  fun checkOnAppStart(context: Context) {
    if (hasPerformedStartupCheck) return
    hasPerformedStartupCheck = true
    checkForUpdates(context = context, isManual = false, onMessage = {})
  }

  fun checkForUpdates(
    context: Context,
    isManual: Boolean,
    onMessage: (String) -> Unit,
  ) {
    if (_uiState.value.isChecking || _uiState.value.isDownloading) return

    val appContext = context.applicationContext
    viewModelScope.launch {
      _uiState.update { it.copy(isChecking = true, downloadError = null) }

      when (val result = GitHubUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)) {
        is UpdateCheckResult.UpdateAvailable -> {
          GitHubUpdateManager.showUpdateNotification(appContext, result.release)
          _uiState.update {
            it.copy(
              isChecking = false,
              availableRelease = result.release,
              showDialog = true,
              downloadedApkFile = null,
              downloadProgress = null,
              downloadError = null,
              awaitingInstallPermission = false,
            )
          }
        }
        UpdateCheckResult.UpToDate -> {
          _uiState.update { it.copy(isChecking = false) }
          if (isManual) {
            onMessage(appContext.getString(R.string.update_up_to_date, BuildConfig.VERSION_NAME))
          }
        }
        is UpdateCheckResult.Error -> {
          _uiState.update { it.copy(isChecking = false) }
          if (isManual) {
            onMessage(appContext.getString(R.string.update_check_error, result.message))
          }
        }
      }
    }
  }

  fun startDownload(
    context: Context,
    onDownloadFinished: (File) -> Unit,
  ) {
    val release = _uiState.value.availableRelease ?: return
    if (_uiState.value.isDownloading) return

    val appContext = context.applicationContext
    downloadJob?.cancel()
    downloadJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isDownloading = true,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes,
            downloadError = null,
            awaitingInstallPermission = false,
          )
        }

        try {
          val apkFile =
            GitHubUpdateManager.downloadApk(appContext, release) { downloaded, total ->
              val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
              _uiState.update {
                it.copy(
                  downloadProgress = progress,
                  downloadedBytes = downloaded,
                  totalBytes = total,
                )
              }
            }

          _uiState.update {
            it.copy(
              isDownloading = false,
              downloadProgress = 1f,
              downloadedApkFile = apkFile,
              downloadError = null,
            )
          }
          onDownloadFinished(apkFile)
        } catch (e: Exception) {
          val errMsg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
          _uiState.update {
            it.copy(
              isDownloading = false,
              downloadError = appContext.getString(R.string.update_download_error, errMsg),
            )
          }
        }
      }
  }

  fun markAwaitingInstallPermission(awaiting: Boolean) {
    _uiState.update { it.copy(awaitingInstallPermission = awaiting) }
  }

  fun dismissDialog() {
    if (_uiState.value.isDownloading) return
    _uiState.update { it.copy(showDialog = false) }
  }
}
