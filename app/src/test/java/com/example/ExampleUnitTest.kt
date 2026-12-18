package com.example

import com.example.data.FirestorePrintUploader
import com.example.print.Yaz70PrintService
import com.example.update.GitHubUpdateManager
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun normalizeDocumentName_stripsPathTraversal() {
    val sanitized = FirestorePrintUploader.normalizeDocumentName("../gizli/dosya")
    assertFalse(sanitized.contains("/"))
    assertFalse(sanitized.contains(".."))
    assertTrue(sanitized.endsWith(".pdf"))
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

  @Test
  fun isNewerVersion_comparesSemanticTagsAccurately() {
    assertTrue(GitHubUpdateManager.isNewerVersion("v1.0.5", "1.0.4"))
    assertTrue(GitHubUpdateManager.isNewerVersion("v1.0.10", "1.0.9"))
    assertTrue(GitHubUpdateManager.isNewerVersion("v1.0.1", "1.0"))
    assertTrue(GitHubUpdateManager.isNewerVersion("v2.0.0", "1.9.99"))
    assertFalse(GitHubUpdateManager.isNewerVersion("v1.0.4", "1.0.4"))
    assertFalse(GitHubUpdateManager.isNewerVersion("v1.0.3", "1.0.4"))
  }

  @Test
  fun printerIds_matchExpectedIdentifiers() {
    assertEquals("yaz70_okul", Yaz70PrintService.PRINTER_ID_SCHOOL)
    assertEquals("yaz70_ev", Yaz70PrintService.PRINTER_ID_HOME)
  }

  @Test
  fun pinValidator_acceptsOnly1770() {
    assertTrue(com.example.ui.PinValidator.isValid("1770"))
    assertFalse(com.example.ui.PinValidator.isValid("0000"))
    assertFalse(com.example.ui.PinValidator.isValid("177"))
    assertFalse(com.example.ui.PinValidator.isValid("17701"))
    assertFalse(com.example.ui.PinValidator.isValid(""))
  }

  @Test
  fun cleanBase64_stripsDataUriPrefixAndWhitespace() {
    val raw = "  data:application/pdf;base64,JVBE\nRi0x\r\nLjQ=  "
    assertEquals("JVBERi0xLjQ=", com.example.bridge.HomeBridgeDownloader.cleanBase64(raw))
  }

  @Test
  fun sortChunksByIndex_ordersOutOfOrderChunksCorrectly() {
    val unsorted =
      listOf(
        com.example.bridge.HomeBridgeDownloader.IndexedChunk(2, "CCC"),
        com.example.bridge.HomeBridgeDownloader.IndexedChunk(0, "AAA"),
        com.example.bridge.HomeBridgeDownloader.IndexedChunk(1, "BBB"),
      )
    val sorted = com.example.bridge.HomeBridgeDownloader.sortChunksByIndex(unsorted)
    assertEquals("AAABBBCCC", sorted.joinToString("") { it.data })
  }
}
