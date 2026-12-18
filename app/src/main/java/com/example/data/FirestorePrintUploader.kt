package com.example.data

import android.util.Base64
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

data class UploadedPrintJob(
  val documentId: String,
  val fileName: String,
  val chunkCount: Int,
  val sizeBytes: Long,
  val collectionName: String,
)

/**
 * Encodes printed PDF bytes to Base64, splits into 600,000-character chunks to stay well under
 * Firestore's 1 MB document limit, and writes to the target Firestore collection (`print_jobs` or
 * `home_print_jobs`) and its `chunks` subcollection.
 */
class FirestorePrintUploader(private val firestore: FirebaseFirestore) {

  suspend fun uploadPdf(
    rawJobName: String?,
    pdfBytes: ByteArray,
    collectionName: String = COLLECTION_PRINT_JOBS,
    initialStatus: String = STATUS_QUEUE,
  ): UploadedPrintJob {
    require(pdfBytes.isNotEmpty()) { "PDF verisi boş." }

    val normalizedName = normalizeDocumentName(rawJobName)
    val base64Content = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)
    val chunks = splitIntoChunks(base64Content, CHUNK_CHAR_LIMIT)

    val jobDocRef = firestore.collection(collectionName).document()
    val chunksCollection = jobDocRef.collection(SUBCOLLECTION_CHUNKS)

    // Upload all Base64 chunks first so listeners (web panel or HomeBridgeService) immediately
    // find every chunk once the parent job document appears.
    chunks.forEachIndexed { index, chunkData ->
      val chunkPayload =
        hashMapOf<String, Any>(
          "index" to index,
          "data" to chunkData,
        )
      chunksCollection.document(index.toString()).set(chunkPayload).awaitResult()
    }

    val parentPayload =
      hashMapOf<String, Any>(
        "name" to normalizedName,
        "type" to "pdf",
        "status" to initialStatus,
        "createdAt" to FieldValue.serverTimestamp(),
        "chunkCount" to chunks.size,
        "size" to pdfBytes.size.toLong(),
      )
    jobDocRef.set(parentPayload).awaitResult()

    return UploadedPrintJob(
      documentId = jobDocRef.id,
      fileName = normalizedName,
      chunkCount = chunks.size,
      sizeBytes = pdfBytes.size.toLong(),
      collectionName = collectionName,
    )
  }

  companion object {
    const val COLLECTION_PRINT_JOBS = "print_jobs"
    const val COLLECTION_HOME_PRINT_JOBS = "home_print_jobs"
    const val SUBCOLLECTION_CHUNKS = "chunks"

    const val STATUS_QUEUE = "queue"
    const val STATUS_PENDING = "pending"
    const val STATUS_DOWNLOADED = "downloaded"

    const val CHUNK_CHAR_LIMIT = 600_000

    fun normalizeDocumentName(rawName: String?, now: Date = Date()): String {
      val cleaned =
        rawName
          ?.trim()
          ?.replace(Regex("[\\\\/:*?\"<>|]"), "_")
          ?.replace("..", "_")
          ?.trim()
          .orEmpty()

      if (cleaned.isEmpty()) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
        return "Belge_${timestamp}.pdf"
      }

      return if (cleaned.lowercase(Locale.ROOT).endsWith(".pdf")) {
        cleaned
      } else {
        "$cleaned.pdf"
      }
    }

    fun splitIntoChunks(content: String, chunkSize: Int = CHUNK_CHAR_LIMIT): List<String> {
      require(chunkSize > 0) { "chunkSize must be positive" }
      if (content.isEmpty()) return emptyList()

      val totalChunks = (content.length + chunkSize - 1) / chunkSize
      val result = ArrayList<String>(totalChunks)
      var start = 0
      while (start < content.length) {
        val end = minOf(start + chunkSize, content.length)
        result.add(content.substring(start, end))
        start = end
      }
      return result
    }
  }
}

suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
  addOnSuccessListener { result ->
    if (continuation.isActive) {
      continuation.resume(result)
    }
  }
  addOnFailureListener { exception ->
    if (continuation.isActive) {
      continuation.resumeWithException(exception)
    }
  }
  addOnCanceledListener {
    if (continuation.isActive) {
      continuation.cancel()
    }
  }
}
