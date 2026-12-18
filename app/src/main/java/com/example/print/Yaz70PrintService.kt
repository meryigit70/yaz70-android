package com.example.print

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrintJobId
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.FirebaseProvider
import com.example.data.FirestorePrintUploader
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android system PrintService exposing two virtual printers:
 * 1. `yaz70_okul` -> "Mustafa Öğretmen Yazdırma Merkezi" (`print_jobs`, status = "queue")
 * 2. `yaz70_ev` -> "Ev Yazıcısı (Direkt Çıktı)" (`home_print_jobs`, status = "pending")
 */
class Yaz70PrintService : PrintService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<PrintJobId, Job>()

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onDestroy() {
    serviceScope.cancel()
    activeJobs.clear()
    super.onDestroy()
  }

  override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession {
    val schoolPrinterId = generatePrinterId(PRINTER_ID_SCHOOL)
    val homePrinterId = generatePrinterId(PRINTER_ID_HOME)

    return Yaz70PrinterDiscoverySession(
      schoolPrinter =
        VirtualPrinterConfig(
          printerId = schoolPrinterId,
          displayName = getString(R.string.printer_display_name),
          description = getString(R.string.printer_description),
        ),
      homePrinter =
        VirtualPrinterConfig(
          printerId = homePrinterId,
          displayName = getString(R.string.printer_home_display_name),
          description = getString(R.string.printer_home_description),
        ),
    )
  }

  override fun onRequestCancelPrintJob(printJob: PrintJob) {
    activeJobs.remove(printJob.id)?.cancel()
    if (printJob.isQueued || printJob.isStarted || printJob.isBlocked) {
      printJob.cancel()
    }
  }

  override fun onPrintJobQueued(printJob: PrintJob) {
    if (printJob.isQueued) {
      printJob.start()
    }

    val jobId = printJob.id
    val rawLabel = printJob.info.label
    val isHomePrinter = printJob.info.printerId?.localId == PRINTER_ID_HOME
    val documentPfd = printJob.document.data

    if (documentPfd == null) {
      val emptyError = getString(R.string.print_empty_document_error)
      failJobOnMain(printJob, emptyError)
      return
    }

    val targetCollection =
      if (isHomePrinter) {
        FirestorePrintUploader.COLLECTION_HOME_PRINT_JOBS
      } else {
        FirestorePrintUploader.COLLECTION_PRINT_JOBS
      }
    val initialStatus =
      if (isHomePrinter) {
        FirestorePrintUploader.STATUS_PENDING
      } else {
        FirestorePrintUploader.STATUS_QUEUE
      }

    val uploadCoroutine =
      serviceScope.launch {
        try {
          val pdfBytes = readPdfBytes(documentPfd)
          if (pdfBytes.isEmpty()) {
            throw IOException(getString(R.string.print_empty_document_error))
          }

          val firestore = FirebaseProvider.getFirestore(applicationContext)
          val uploader = FirestorePrintUploader(firestore)
          val uploaded =
            uploader.uploadPdf(
              rawJobName = rawLabel,
              pdfBytes = pdfBytes,
              collectionName = targetCollection,
              initialStatus = initialStatus,
            )

          withContext(Dispatchers.Main) {
            if (printJob.isStarted) {
              printJob.complete()
            }
            val successMsg =
              if (isHomePrinter) {
                getString(R.string.print_home_upload_success)
              } else {
                getString(R.string.print_upload_success)
              }
            Toast.makeText(applicationContext, successMsg, Toast.LENGTH_LONG).show()
            showCompletionNotification(uploaded.fileName, isHomePrinter)
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          Log.e(TAG, "Failed to upload print job to Firestore ($targetCollection)", e)
          val reason = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
          withContext(Dispatchers.Main) {
            failJobOnMain(printJob, reason)
          }
        } finally {
          activeJobs.remove(jobId)
        }
      }

    activeJobs[jobId] = uploadCoroutine
  }

  private fun failJobOnMain(printJob: PrintJob, reason: String) {
    val errorText = getString(R.string.print_upload_error_prefix, reason)
    if (printJob.isQueued || printJob.isStarted || printJob.isBlocked) {
      printJob.fail(errorText)
    }
    Toast.makeText(applicationContext, errorText, Toast.LENGTH_LONG).show()
  }

  private fun readPdfBytes(pfd: ParcelFileDescriptor): ByteArray {
    return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { inputStream ->
      inputStream.readBytes()
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.print_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply { description = getString(R.string.print_notification_channel_desc) }
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(channel)
    }
  }

  private fun showCompletionNotification(fileName: String, isHomePrinter: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val bodyText =
      if (isHomePrinter) {
        getString(R.string.print_home_notification_body, fileName)
      } else {
        getString(R.string.print_notification_body, fileName)
      }

    val notification =
      NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_cloud_print)
        .setContentTitle(getString(R.string.print_notification_title))
        .setContentText(bodyText)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(this).notify((fileName + isHomePrinter).hashCode(), notification)
  }

  private data class VirtualPrinterConfig(
    val printerId: PrinterId,
    val displayName: String,
    val description: String,
  )

  private class Yaz70PrinterDiscoverySession(
    private val schoolPrinter: VirtualPrinterConfig,
    private val homePrinter: VirtualPrinterConfig,
  ) : PrinterDiscoverySession() {

    private val printersById: Map<PrinterId, VirtualPrinterConfig> =
      mapOf(
        schoolPrinter.printerId to schoolPrinter,
        homePrinter.printerId to homePrinter,
      )

    private fun buildPrinterInfo(config: VirtualPrinterConfig): PrinterInfo {
      val resolution300Dpi =
        PrintAttributes.Resolution(
          "yaz70_300dpi",
          "300x300 DPI",
          300,
          300,
        )

      val capabilities =
        PrinterCapabilitiesInfo.Builder(config.printerId)
          .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
          .addMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape(), false)
          .addResolution(resolution300Dpi, true)
          .setColorModes(
            PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
            PrintAttributes.COLOR_MODE_COLOR,
          )
          .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
          .build()

      return PrinterInfo.Builder(config.printerId, config.displayName, PrinterInfo.STATUS_IDLE)
        .setDescription(config.description)
        .setIconResourceId(R.mipmap.ic_launcher)
        .setCapabilities(capabilities)
        .build()
    }

    private fun allPrinterInfos(): List<PrinterInfo> =
      listOf(buildPrinterInfo(schoolPrinter), buildPrinterInfo(homePrinter))

    override fun onStartPrinterDiscovery(priorityList: List<PrinterId>) {
      addPrinters(allPrinterInfos())
    }

    override fun onStopPrinterDiscovery() = Unit

    override fun onValidatePrinters(printerIds: List<PrinterId>) {
      val matched = printerIds.mapNotNull { printersById[it] }.map { buildPrinterInfo(it) }
      if (matched.isNotEmpty()) {
        addPrinters(matched)
      }
    }

    override fun onStartPrinterStateTracking(printerId: PrinterId) {
      printersById[printerId]?.let { config ->
        addPrinters(listOf(buildPrinterInfo(config)))
      }
    }

    override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

    override fun onDestroy() = Unit
  }

  companion object {
    private const val TAG = "Yaz70PrintService"
    const val PRINTER_ID_SCHOOL = "yaz70_okul"
    const val PRINTER_ID_HOME = "yaz70_ev"
    private const val NOTIFICATION_CHANNEL_ID = "yaz70_print_status"
  }
}
