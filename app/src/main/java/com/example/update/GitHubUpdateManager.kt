package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class GitHubReleaseInfo(
  val tagName: String,
  val versionName: String,
  val releaseNotes: String,
  val apkDownloadUrl: String,
  val apkFileName: String,
  val apkSizeBytes: Long,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
  data object UpToDate : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdateManager {

  const val LATEST_RELEASE_API_URL =
    "https://api.github.com/repos/meryigit70/yaz70-android/releases/latest"

  private const val UPDATE_CHANNEL_ID = "yaz70_app_updates"
  private const val UPDATE_NOTIFICATION_ID = 7002
  private const val CONNECT_TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 30_000
  private const val MAX_REDIRECTS = 5

  suspend fun checkForUpdate(
    currentVersion: String = BuildConfig.VERSION_NAME,
  ): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      try {
        val connection = openGetConnection(LATEST_RELEASE_API_URL, acceptJson = true)
        try {
          val statusCode = connection.responseCode
          if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
            return@withContext UpdateCheckResult.UpToDate
          }
          if (statusCode !in 200..299) {
            return@withContext UpdateCheckResult.Error("HTTP $statusCode")
          }

          val bodyText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
          val release = parseReleaseJson(bodyText)
            ?: return@withContext UpdateCheckResult.UpToDate

          if (isNewerVersion(release.tagName, currentVersion)) {
            UpdateCheckResult.UpdateAvailable(release)
          } else {
            UpdateCheckResult.UpToDate
          }
        } finally {
          connection.disconnect()
        }
      } catch (e: Exception) {
        UpdateCheckResult.Error(e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
      }
    }

  suspend fun downloadApk(
    context: Context,
    release: GitHubReleaseInfo,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
  ): File =
    withContext(Dispatchers.IO) {
      if (!isAllowedGitHubDownloadUrl(release.apkDownloadUrl)) {
        throw IOException("Güvenilmeyen indirme adresi.")
      }

      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      updatesDir.listFiles()?.forEach { oldFile ->
        if (oldFile.isFile) oldFile.delete()
      }

      val safeTag = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
      val partFile = File(updatesDir, "yaz70_${safeTag}.apk.part")
      val finalFile = File(updatesDir, "yaz70_${safeTag}.apk")

      val connection = openGetConnection(release.apkDownloadUrl, acceptJson = false)
      try {
        val statusCode = connection.responseCode
        if (statusCode !in 200..299) {
          throw IOException("APK indirme hatası (HTTP $statusCode)")
        }

        val contentLength =
          connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes

        connection.inputStream.use { input ->
          FileOutputStream(partFile).use { output ->
            val buffer = ByteArray(8 * 1024)
            var downloaded = 0L
            var lastReported = 0L

            while (true) {
              currentCoroutineContext().ensureActive()
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              downloaded += read

              if (downloaded - lastReported >= 32 * 1024 || downloaded == contentLength) {
                lastReported = downloaded
                onProgress(downloaded, contentLength)
              }
            }
            output.flush()
            onProgress(downloaded, if (contentLength > 0L) contentLength else downloaded)
          }
        }
      } catch (e: Exception) {
        partFile.delete()
        throw e
      } finally {
        connection.disconnect()
      }

      if (finalFile.exists()) finalFile.delete()
      if (!partFile.renameTo(finalFile)) {
        throw IOException("İndirilen APK dosyası hazırlanamadı.")
      }
      if (!isValidApkArchive(finalFile)) {
        finalFile.delete()
        throw IOException("İndirilen dosya geçerli bir APK paketi değil.")
      }
      finalFile
    }

  fun isValidApkArchive(file: File): Boolean {
    if (!file.exists() || file.length() < 4L) return false
    return runCatching {
      file.inputStream().use { input ->
        val header = ByteArray(4)
        val read = input.read(header)
        read == 4 &&
          header[0] == 0x50.toByte() &&
          header[1] == 0x4B.toByte() &&
          header[2] == 0x03.toByte() &&
          header[3] == 0x04.toByte()
      }
    }.getOrDefault(false)
  }

  fun createInstallApkIntent(context: Context, apkFile: File): Intent {
    val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
    val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
    val installIntent =
      Intent(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        setDataAndType(apkUri, "application/vnd.android.package-archive")
        clipData = android.content.ClipData.newRawUri("apk", apkUri)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

    // Explicitly grant URI read permission to every resolved installer package (important on
    // Huawei EMUI/HarmonyOS and Honor MagicOS Android 10-15 devices).
    val resolvers =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.queryIntentActivities(
          installIntent,
          PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.queryIntentActivities(
          installIntent,
          PackageManager.MATCH_DEFAULT_ONLY,
        )
      }
    for (resolveInfo in resolvers) {
      val targetPackage = resolveInfo.activityInfo?.packageName ?: continue
      runCatching {
        context.grantUriPermission(
          targetPackage,
          apkUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
    }

    return installIntent
  }

  fun showUpdateNotification(context: Context, release: GitHubReleaseInfo) {
    val appContext = context.applicationContext
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = appContext.getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
            UPDATE_CHANNEL_ID,
            appContext.getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply { description = appContext.getString(R.string.update_channel_desc) }
      manager?.createNotificationChannel(channel)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val openIntent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        appContext,
        201,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(appContext, UPDATE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_cloud_print)
        .setContentTitle(appContext.getString(R.string.update_notification_title, release.tagName))
        .setContentText(appContext.getString(R.string.update_notification_body))
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()

    NotificationManagerCompat.from(appContext).notify(UPDATE_NOTIFICATION_ID, notification)
  }

  fun parseReleaseJson(jsonText: String): GitHubReleaseInfo? {
    val root = JSONObject(jsonText)
    val tagName = root.optString("tag_name", "").trim()
    if (tagName.isEmpty()) return null

    val releaseNotes = root.optString("body", "").trim()
    val assets = root.optJSONArray("assets") ?: return null

    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      val assetName = asset.optString("name", "").trim()
      val downloadUrl = asset.optString("browser_download_url", "").trim()
      val sizeBytes = asset.optLong("size", 0L)

      if (assetName.endsWith(".apk", ignoreCase = true) && isAllowedGitHubDownloadUrl(downloadUrl)) {
        return GitHubReleaseInfo(
          tagName = tagName,
          versionName = normalizeVersion(tagName),
          releaseNotes = releaseNotes,
          apkDownloadUrl = downloadUrl,
          apkFileName = assetName,
          apkSizeBytes = sizeBytes,
        )
      }
    }
    return null
  }

  fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
    val remoteParts = parseVersionNumbers(remoteTag)
    val currentParts = parseVersionNumbers(currentVersion)
    val maxLen = maxOf(remoteParts.size, currentParts.size)
    for (i in 0 until maxLen) {
      val r = remoteParts.getOrElse(i) { 0 }
      val c = currentParts.getOrElse(i) { 0 }
      if (r != c) return r > c
    }
    return false
  }

  fun normalizeVersion(raw: String): String {
    return raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
  }

  private fun parseVersionNumbers(raw: String): List<Int> {
    val normalized = normalizeVersion(raw)
    if (normalized.isEmpty()) return listOf(0)
    return normalized.split('.').map { segment ->
      segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }
  }

  fun isAllowedGitHubDownloadUrl(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val host = Uri.parse(url).host?.lowercase() ?: return false
    return host == "github.com" ||
      host.endsWith(".github.com") ||
      host == "githubusercontent.com" ||
      host.endsWith(".githubusercontent.com")
  }

  private fun openGetConnection(startUrl: String, acceptJson: Boolean): HttpURLConnection {
    var currentUrl = startUrl
    var redirectCount = 0

    while (true) {
      val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        instanceFollowRedirects = false
        setRequestProperty("User-Agent", "Yaz70-Bulut-Yazici-Android/${BuildConfig.VERSION_NAME}")
        if (acceptJson) {
          setRequestProperty("Accept", "application/vnd.github+json")
        }
      }

      val status = connection.responseCode
      if (
        status == HttpURLConnection.HTTP_MOVED_PERM ||
          status == HttpURLConnection.HTTP_MOVED_TEMP ||
          status == HttpURLConnection.HTTP_SEE_OTHER ||
          status == 307 ||
          status == 308
      ) {
        val location = connection.getHeaderField("Location")
        connection.disconnect()
        if (location.isNullOrBlank() || redirectCount >= MAX_REDIRECTS) {
          throw IOException("Yönlendirme hatası.")
        }
        if (!location.startsWith("https://", ignoreCase = true)) {
          throw IOException("Güvensiz yönlendirme engellendi.")
        }
        currentUrl = location
        redirectCount++
        continue
      }

      return connection
    }
  }
}
