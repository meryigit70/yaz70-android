package com.example.bridge

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.FirebaseProvider
import com.example.data.FirestorePrintUploader
import com.example.data.awaitResult
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Persistent ForegroundService ("Ev Yazıcı Köprüsü") that listens in real time to
 * `home_print_jobs` where `status == "pending"`, reassembles Base64 chunks, writes the PDF into
 * `Download/Yaz70_Ev/`, and updates the job status to `"downloaded"`.
 */
class HomeBridgeService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var snapshotListener: ListenerRegistration? = null
  private val processingJobIds = ConcurrentHashMap.newKeySet<String>()

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannels()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      HomeBridgeStateHolder.setSavedEnabled(this, false)
      stopBridgeAndSelf()
      return START_NOT_STICKY
    }

    startAsForeground()
    HomeBridgeStateHolder.setSavedEnabled(this, true)
    HomeBridgeStateHolder.markRunning()
    attachHomeQueueListener()

    return START_STICKY
  }

  override fun onDestroy() {
    snapshotListener?.remove()
    snapshotListener = null
    processingJobIds.clear()
    serviceScope.cancel()
    HomeBridgeStateHolder.markStopped()
    super.onDestroy()
  }

  private fun stopBridgeAndSelf() {
    snapshotListener?.remove()
    snapshotListener = null
    HomeBridgeStateHolder.markStopped()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun startAsForeground() {
    val notification = buildForegroundNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        FOREGROUND_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(FOREGROUND_NOTIFICATION_ID, notification)
    }
  }

  private fun attachHomeQueueListener() {
    if (snapshotListener != null) return

    val firestore = FirebaseProvider.getFirestore(applicationContext)
    snapshotListener =
      firestore
        .collection(FirestorePrintUploader.COLLECTION_HOME_PRINT_JOBS)
        .whereEqualTo("status", FirestorePrintUploader.STATUS_PENDING)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            Log.e(TAG, "Firestore home_print_jobs listener error", error)
            HomeBridgeStateHolder.recordError(
              error.localizedMessage ?: "Firestore bağlantı hatası"
            )
            return@addSnapshotListener
          }

          val documents = snapshot?.documents.orEmpty()
          for (doc in documents) {
            if (processingJobIds.add(doc.id)) {
              serviceScope.launch {
                try {
                  processPendingDocument(doc)
                } finally {
                  processingJobIds.remove(doc.id)
                }
              }
            }
          }
        }
  }

  private suspend fun processPendingDocument(jobDoc: DocumentSnapshot) {
    val docId = jobDoc.id
    val rawName = jobDoc.getString("name")
    val normalizedFileName = FirestorePrintUploader.normalizeDocumentName(rawName)
    val expectedChunkCount = jobDoc.getLong("chunkCount")?.toInt() ?: 0

    try {
      val chunksQuery =
        jobDoc.reference
          .collection(FirestorePrintUploader.SUBCOLLECTION_CHUNKS)
          .orderBy("index", Query.Direction.ASCENDING)

      var chunkDocs = chunksQuery.get().awaitResult().documents
      var retries = 0
      while (
        (chunkDocs.isEmpty() || (expectedChunkCount > 0 && chunkDocs.size < expectedChunkCount)) &&
          retries < 3
      ) {
        delay(1500L)
        chunkDocs = chunksQuery.get().awaitResult().documents
        retries++
      }

      if (chunkDocs.isEmpty()) {
        Log.w(TAG, "Job $docId has no chunks yet; skipping for now")
        return
      }
      if (expectedChunkCount > 0 && chunkDocs.size < expectedChunkCount) {
        Log.w(
          TAG,
          "Job $docId incomplete chunks (${chunkDocs.size}/$expectedChunkCount); will retry later",
        )
        return
      }

      val combinedBase64 = StringBuilder()
      for (chunk in chunkDocs) {
        val part = chunk.getString("data").orEmpty()
        combinedBase64.append(part)
      }

      val pdfBytes = Base64.decode(combinedBase64.toString(), Base64.DEFAULT)
      if (pdfBytes.isEmpty()) {
        throw IOException("PDF verisi çözümlenemedi ($docId).")
      }

      val savedFileName = savePdfToHomeFolder(normalizedFileName, pdfBytes)

      jobDoc.reference
        .update(
          mapOf(
            "status" to FirestorePrintUploader.STATUS_DOWNLOADED,
            "downloadedAt" to FieldValue.serverTimestamp(),
          )
        )
        .awaitResult()

      HomeBridgeStateHolder.recordDownload(savedFileName)
      updateForegroundNotification()
      showFileSavedNotification(savedFileName)
      Log.i(TAG, "Downloaded home print job $docId -> Download/$TARGET_SUBFOLDER/$savedFileName")
    } catch (e: Exception) {
      Log.e(TAG, "Failed processing home print job $docId", e)
      HomeBridgeStateHolder.recordError(e.localizedMessage ?: e.javaClass.simpleName)
    }
  }

  private fun savePdfToHomeFolder(fileName: String, pdfBytes: ByteArray): String {
    val safeName = FirestorePrintUploader.normalizeDocumentName(fileName)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$TARGET_SUBFOLDER"
      val contentValues =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, safeName)
          put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
          put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
          put(MediaStore.Downloads.IS_PENDING, 1)
        }

      val resolver = contentResolver
      val uri =
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
          ?: throw IOException("MediaStore kaydı oluşturulamadı: $safeName")

      try {
        resolver.openOutputStream(uri)?.use { out ->
          out.write(pdfBytes)
          out.flush()
        } ?: throw IOException("PDF çıkış akışı açılamadı: $safeName")

        val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
        resolver.update(uri, doneValues, null, null)
        return safeName
      } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
      }
    } else {
      @Suppress("DEPRECATION")
      val downloadsDir =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      val targetDir = File(downloadsDir, TARGET_SUBFOLDER)
      if (!targetDir.exists() && !targetDir.mkdirs()) {
        throw IOException("Klasör oluşturulamadı: ${targetDir.absolutePath}")
      }

      val targetFile = resolveUniqueFile(targetDir, safeName)
      FileOutputStream(targetFile).use { out ->
        out.write(pdfBytes)
        out.flush()
      }
      return targetFile.name
    }
  }

  private fun resolveUniqueFile(directory: File, desiredName: String): File {
    var candidate = File(directory, desiredName)
    if (!candidate.exists()) return candidate

    val base = desiredName.removeSuffix(".pdf")
    var counter = 1
    while (candidate.exists()) {
      candidate = File(directory, "${base}_($counter).pdf")
      counter++
    }
    return candidate
  }

  private fun createNotificationChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return

      val bridgeChannel =
        NotificationChannel(
            BRIDGE_CHANNEL_ID,
            getString(R.string.bridge_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = getString(R.string.bridge_notification_channel_desc)
            setShowBadge(false)
          }

      val savedChannel =
        NotificationChannel(
            SAVED_CHANNEL_ID,
            getString(R.string.print_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply { description = getString(R.string.print_notification_channel_desc) }

      manager.createNotificationChannel(bridgeChannel)
      manager.createNotificationChannel(savedChannel)
    }
  }

  private fun buildForegroundNotification(): Notification {
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openAppPendingIntent =
      PendingIntent.getActivity(
        this,
        101,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent = Intent(this, HomeBridgeService::class.java).apply { action = ACTION_STOP }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        102,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val state = HomeBridgeStateHolder.state.value
    val contentText =
      if (state.lastDownloadedFile != null) {
        getString(
          R.string.bridge_notification_last_saved,
          state.lastDownloadedFile,
          state.downloadedCount,
        )
      } else {
        getString(R.string.bridge_notification_listening)
      }

    return NotificationCompat.Builder(this, BRIDGE_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_cloud_print)
      .setContentTitle(getString(R.string.bridge_notification_title))
      .setContentText(contentText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openAppPendingIntent)
      .addAction(
        0,
        getString(R.string.bridge_notification_stop_action),
        stopPendingIntent,
      )
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  private fun updateForegroundNotification() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }
    NotificationManagerCompat.from(this)
      .notify(FOREGROUND_NOTIFICATION_ID, buildForegroundNotification())
  }

  private fun showFileSavedNotification(fileName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val notification =
      NotificationCompat.Builder(this, SAVED_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_cloud_print)
        .setContentTitle(getString(R.string.bridge_saved_notification_title))
        .setContentText(getString(R.string.bridge_saved_notification_body, fileName))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()

    NotificationManagerCompat.from(this).notify(fileName.hashCode(), notification)
  }

  companion object {
    private const val TAG = "HomeBridgeService"
    const val ACTION_START = "com.meryigit.yaz70printer.action.START_HOME_BRIDGE"
    const val ACTION_STOP = "com.meryigit.yaz70printer.action.STOP_HOME_BRIDGE"
    const val TARGET_SUBFOLDER = "Yaz70_Ev"

    private const val BRIDGE_CHANNEL_ID = "yaz70_home_bridge_channel"
    private const val SAVED_CHANNEL_ID = "yaz70_print_status"
    private const val FOREGROUND_NOTIFICATION_ID = 7001

    fun start(context: Context) {
      val intent = Intent(context, HomeBridgeService::class.java).apply { action = ACTION_START }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, HomeBridgeService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }
}
