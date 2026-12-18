package com.example.bridge

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.example.data.FirebaseProvider
import com.example.data.FirestorePrintUploader
import com.example.data.awaitResult
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class HomeSyncSummary(
  val downloadedFiles: List<String>,
  val firstError: Exception? = null,
)

/**
 * Shared engine for fetching pending `home_print_jobs`, sorting chunks in Kotlin (avoiding
 * Firestore composite index requirements), cleaning `data:...;base64,` prefixes & whitespace,
 * saving PDFs via MediaStore.Downloads with legacy directory fallback, and updating status to
 * `downloaded`.
 */
object HomeBridgeDownloader {

  private const val TAG = "HomeBridgeDownloader"
  const val TARGET_SUBFOLDER = "Yaz70_Ev"

  suspend fun forceScanPendingJobs(
    context: Context,
    processingIds: MutableSet<String>,
    onFileSaved: (String) -> Unit,
    onError: (Exception) -> Unit,
  ): HomeSyncSummary =
    withContext(Dispatchers.IO) {
      val downloaded = mutableListOf<String>()
      var firstError: Exception? = null

      try {
        val firestore = FirebaseProvider.getFirestore(context.applicationContext)
        // Strictly NO .orderBy(...) to prevent Firestore composite index failures.
        val snapshot =
          firestore
            .collection(FirestorePrintUploader.COLLECTION_HOME_PRINT_JOBS)
            .whereEqualTo("status", FirestorePrintUploader.STATUS_PENDING)
            .get()
            .awaitResult()

        for (doc in snapshot.documents) {
          if (processingIds.add(doc.id)) {
            try {
              val saved = processPendingDocument(context, doc)
              if (saved != null) {
                downloaded.add(saved)
                onFileSaved(saved)
              }
            } catch (e: Exception) {
              if (firstError == null) firstError = e
              onError(e)
            } finally {
              processingIds.remove(doc.id)
            }
          }
        }
      } catch (e: Exception) {
        if (firstError == null) firstError = e
        onError(e)
      }

      HomeSyncSummary(downloadedFiles = downloaded, firstError = firstError)
    }

  suspend fun processPendingDocument(
    context: Context,
    jobDoc: DocumentSnapshot,
  ): String? =
    withContext(Dispatchers.IO) {
      val docId = jobDoc.id
      val rawName = jobDoc.getString("name")
      val normalizedFileName = FirestorePrintUploader.normalizeDocumentName(rawName)
      val expectedChunkCount = jobDoc.getLong("chunkCount")?.toInt() ?: 0

      // Fetch chunks WITHOUT .orderBy(...) and sort in Kotlin by `index`.
      val chunksRef = jobDoc.reference.collection(FirestorePrintUploader.SUBCOLLECTION_CHUNKS)
      var chunkDocs = chunksRef.get().awaitResult().documents
      var retries = 0
      while (
        expectedChunkCount > 0 && chunkDocs.size < expectedChunkCount && retries < 3
      ) {
        delay(1200L)
        chunkDocs = chunksRef.get().awaitResult().documents
        retries++
      }

      val combinedBase64 =
        if (chunkDocs.isNotEmpty()) {
          val orderedChunks =
            sortChunksByIndex(
              chunkDocs.map { chunk ->
                IndexedChunk(
                  index = chunk.getLong("index")?.toInt() ?: chunk.id.toIntOrNull() ?: Int.MAX_VALUE,
                  data = chunk.getString("data").orEmpty(),
                )
              }
            )
          buildString {
            for (part in orderedChunks) {
              append(part.data)
            }
          }
        } else {
          // Fallback in case a web upload stored Base64 directly on the parent document.
          jobDoc.getString("data")
            ?: jobDoc.getString("content")
            ?: jobDoc.getString("base64")
            ?: throw IOException("Belge parçaları bulunamadı ($docId).")
        }

      val pdfBytes = decodePdfBase64(combinedBase64)
      if (pdfBytes.isEmpty()) {
        throw IOException("PDF Base64 verisi boş ($docId).")
      }

      val savedFileName = savePdfToYaz70Ev(context.applicationContext, normalizedFileName, pdfBytes)

      jobDoc.reference
        .update(
          mapOf(
            "status" to FirestorePrintUploader.STATUS_DOWNLOADED,
            "downloadedAt" to FieldValue.serverTimestamp(),
          )
        )
        .awaitResult()

      Log.i(TAG, "Saved home print job $docId -> Download/$TARGET_SUBFOLDER/$savedFileName")
      savedFileName
    }

  data class IndexedChunk(val index: Int, val data: String)

  fun sortChunksByIndex(chunks: List<IndexedChunk>): List<IndexedChunk> =
    chunks.sortedBy { it.index }

  /**
   * Strips any `data:...;base64,` URI prefix (everything up to and including the first comma)
   * and removes all whitespace/line breaks before Base64 decoding.
   */
  fun cleanBase64(raw: String): String {
    val trimmed = raw.trim()
    val withoutPrefix =
      if (trimmed.startsWith("data:", ignoreCase = true) && trimmed.contains(',')) {
        trimmed.substringAfter(',')
      } else if (trimmed.take(80).contains(";base64,", ignoreCase = true)) {
        trimmed.substringAfter(',')
      } else {
        trimmed
      }
    return withoutPrefix.replace(Regex("\\s+"), "")
  }

  fun decodePdfBase64(raw: String): ByteArray {
    val cleaned = cleanBase64(raw)
    if (cleaned.isEmpty()) return ByteArray(0)
    return Base64.decode(cleaned, Base64.DEFAULT)
  }

  /**
   * Android 10 (API 29)+: saves via [MediaStore.Downloads] into `Download/Yaz70_Ev`.
   * If MediaStore throws any error (e.g. OEM quirk), falls back to legacy public Downloads folder.
   */
  fun savePdfToYaz70Ev(context: Context, fileName: String, pdfBytes: ByteArray): String {
    val safeName = FirestorePrintUploader.normalizeDocumentName(fileName)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      try {
        return saveViaMediaStore(context, safeName, pdfBytes)
      } catch (mediaStoreError: Exception) {
        Log.w(
          TAG,
          "MediaStore save failed on API ${Build.VERSION.SDK_INT}, trying legacy fallback",
          mediaStoreError,
        )
        try {
          return saveViaLegacyDownloads(safeName, pdfBytes)
        } catch (legacyError: Exception) {
          throw IOException(
            "Dosya kaydedilemedi (MediaStore: ${mediaStoreError.localizedMessage} | Yedek: ${legacyError.localizedMessage})",
            legacyError,
          )
        }
      }
    }

    return saveViaLegacyDownloads(safeName, pdfBytes)
  }

  private fun saveViaMediaStore(context: Context, safeName: String, pdfBytes: ByteArray): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      throw IllegalStateException("MediaStore.Downloads requires API 29+")
    }

    val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$TARGET_SUBFOLDER"
    val contentValues =
      ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
        put(MediaStore.Downloads.IS_PENDING, 1)
      }

    val resolver = context.contentResolver
    val uri =
      resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
        ?: throw IOException("MediaStore kaydı oluşturulamadı: $safeName")

    try {
      resolver.openOutputStream(uri)?.use { out ->
        out.write(pdfBytes)
        out.flush()
      } ?: throw IOException("MediaStore çıkış akışı açılamadı: $safeName")

      val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      resolver.update(uri, doneValues, null, null)
      return safeName
    } catch (e: Exception) {
      runCatching { resolver.delete(uri, null, null) }
      throw e
    }
  }

  private fun saveViaLegacyDownloads(safeName: String, pdfBytes: ByteArray): String {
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
}
