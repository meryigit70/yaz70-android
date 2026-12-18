package com.example.bridge

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.FirebaseProvider
import com.example.data.FirestorePrintUploader
import com.google.firebase.firestore.ListenerRegistration
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Persistent ForegroundService ("Ev Yazıcı Köprüsü") that listens in real time to
 * `home_print_jobs` (`status == "pending"`, without composite-index `orderBy`), force-scans via
 * `get()` on every start/manual trigger, saves PDFs to `Download/Yaz70_Ev/`, marks them
 * `"downloaded"`, and surfaces any error live inside the persistent notification.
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

    // Force-scan pending jobs via get() on every service start and manual sync request.
    triggerForceScan()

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

    try {
      val firestore = FirebaseProvider.getFirestore(applicationContext)
      // Strictly NO .orderBy(...) so Firestore never demands a composite index.
      snapshotListener =
        firestore
          .collection(FirestorePrintUploader.COLLECTION_HOME_PRINT_JOBS)
          .whereEqualTo("status", FirestorePrintUploader.STATUS_PENDING)
          .addSnapshotListener { snapshot, error ->
            if (error != null) {
              handleError(error)
              return@addSnapshotListener
            }

            val documents = snapshot?.documents.orEmpty()
            for (doc in documents) {
              if (processingJobIds.add(doc.id)) {
                serviceScope.launch {
                  try {
                    val savedFileName = HomeBridgeDownloader.processPendingDocument(this@HomeBridgeService, doc)
                    if (savedFileName != null) {
                      onDocumentSaved(savedFileName)
                    }
                  } catch (e: Exception) {
                    handleError(e)
                  } finally {
                    processingJobIds.remove(doc.id)
                  }
                }
              }
            }
          }
    } catch (e: Exception) {
      handleError(e)
    }
  }

  private fun triggerForceScan() {
    serviceScope.launch {
      HomeBridgeDownloader.forceScanPendingJobs(
        context = applicationContext,
        processingIds = processingJobIds,
        onFileSaved = { savedFileName -> onDocumentSaved(savedFileName) },
        onError = { error -> handleError(error) },
      )
    }
  }

  private fun onDocumentSaved(savedFileName: String) {
    HomeBridgeStateHolder.recordDownload(savedFileName)
    updateForegroundNotification()
    showFileSavedNotification(savedFileName)
  }

  private fun handleError(e: Exception) {
    Log.e(TAG, "HomeBridgeService error", e)
    val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
    HomeBridgeStateHolder.recordError("Hata: $detail")
    updateForegroundNotification()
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
      when {
        !state.lastError.isNullOrBlank() -> state.lastError
        state.lastDownloadedFile != null ->
          getString(
            R.string.bridge_notification_last_saved,
            state.lastDownloadedFile,
            state.downloadedCount,
          )
        else -> getString(R.string.bridge_notification_listening)
      }

    return NotificationCompat.Builder(this, BRIDGE_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_cloud_print)
      .setContentTitle(getString(R.string.bridge_notification_title))
      .setContentText(contentText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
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
    const val ACTION_SYNC_NOW = "com.meryigit.yaz70printer.action.SYNC_HOME_BRIDGE_NOW"

    private const val BRIDGE_CHANNEL_ID = "yaz70_home_bridge_channel"
    private const val SAVED_CHANNEL_ID = "yaz70_print_status"
    private const val FOREGROUND_NOTIFICATION_ID = 7001

    fun start(context: Context) {
      val intent = Intent(context, HomeBridgeService::class.java).apply { action = ACTION_START }
      ContextCompat.startForegroundService(context, intent)
    }

    fun syncNow(context: Context) {
      val intent = Intent(context, HomeBridgeService::class.java).apply { action = ACTION_SYNC_NOW }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, HomeBridgeService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }
}
