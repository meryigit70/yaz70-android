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
 * Android system PrintService exposing "Mustafa Öğretmen Yazdırma Merkezi" as a virtual printer
 * that reads printed PDF bytes and uploads them directly to Firebase Firestore.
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
    val printerId = generatePrinterId(PRINTER_LOCAL_ID)
    return Yaz70PrinterDiscoverySession(
      printerId = printerId,
      printerName = getString(R.string.printer_display_name),
      printerDescription = getString(R.string.printer_description),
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
    val documentPfd = printJob.document.data

    if (documentPfd == null) {
      val emptyError = getString(R.string.print_empty_document_error)
      failJobOnMain(printJob, emptyError)
      return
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
          val uploaded = uploader.uploadPdf(rawJobName = rawLabel, pdfBytes = pdfBytes)

          withContext(Dispatchers.Main) {
            if (printJob.isStarted) {
              printJob.complete()
            }
            val successMsg = getString(R.string.print_upload_success)
            Toast.makeText(applicationContext, successMsg, Toast.LENGTH_LONG).show()
            showCompletionNotification(uploaded.fileName)
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          Log.e(TAG, "Failed to upload print job to Firestore", e)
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

  private fun showCompletionNotification(fileName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val notification =
      NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_cloud_print)
        .setContentTitle(getString(R.string.print_notification_title))
        .setContentText(getString(R.string.print_notification_body, fileName))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(this).notify(fileName.hashCode(), notification)
  }

  private class Yaz70PrinterDiscoverySession(
    private val printerId: PrinterId,
    private val printerName: String,
    private val printerDescription: String,
  ) : PrinterDiscoverySession() {

    private fun buildPrinterInfo(): PrinterInfo {
      val resolution300Dpi =
        PrintAttributes.Resolution(
          "yaz70_300dpi",
          "300x300 DPI",
          300,
          300,
        )

      val capabilities =
        PrinterCapabilitiesInfo.Builder(printerId)
          .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
          .addMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape(), false)
          .addResolution(resolution300Dpi, true)
          .setColorModes(
            PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
            PrintAttributes.COLOR_MODE_COLOR,
          )
          .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
          .build()

      return PrinterInfo.Builder(printerId, printerName, PrinterInfo.STATUS_IDLE)
        .setDescription(printerDescription)
        .setIconResourceId(R.mipmap.ic_launcher)
        .setCapabilities(capabilities)
        .build()
    }

    override fun onStartPrinterDiscovery(priorityList: List<PrinterId>) {
      addPrinters(listOf(buildPrinterInfo()))
    }

    override fun onStopPrinterDiscovery() = Unit

    override fun onValidatePrinters(printerIds: List<PrinterId>) {
      if (printerId in printerIds) {
        addPrinters(listOf(buildPrinterInfo()))
      }
    }

    override fun onStartPrinterStateTracking(printerId: PrinterId) {
      if (printerId == this.printerId) {
        addPrinters(listOf(buildPrinterInfo()))
      }
    }

    override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

    override fun onDestroy() = Unit
  }

  companion object {
    private const val TAG = "Yaz70PrintService"
    const val PRINTER_LOCAL_ID = "yaz70_mustafa_ogretmen_printer"
    private const val NOTIFICATION_CHANNEL_ID = "yaz70_print_status"
  }
}
