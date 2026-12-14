package com.example

import com.example.data.FirestorePrintUploader
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun normalizeDocumentName_appendsPdfWhenMissing() {
    assertEquals("Sinav_Sorulari.pdf", FirestorePrintUploader.normalizeDocumentName("Sinav_Sorulari"))
  }

  @Test
  fun normalizeDocumentName_preservesExistingPdfExtension() {
    assertEquals("DersNotu.PDF", FirestorePrintUploader.normalizeDocumentName("DersNotu.PDF"))
  }

  @Test
  fun normalizeDocumentName_generatesTimestampedFallbackWhenBlank() {
    val result = FirestorePrintUploader.normalizeDocumentName("   ", Date(0L))
    assertTrue(result.startsWith("Belge_"))
    assertTrue(result.endsWith(".pdf"))
  }

  @Test
  fun splitIntoChunks_splitsBy600kLimit() {
    val largeBase64 = "A".repeat(1_350_000)
    val chunks = FirestorePrintUploader.splitIntoChunks(largeBase64)
    assertEquals(3, chunks.size)
    assertEquals(600_000, chunks[0].length)
    assertEquals(600_000, chunks[1].length)
    assertEquals(150_000, chunks[2].length)
  }
}
