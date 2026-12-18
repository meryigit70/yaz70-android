package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.update.GitHubUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `app and dual printer display names match configuration`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Yaz70 Bulut Yazıcı", context.getString(R.string.app_name))
    assertEquals(
      "Mustafa Öğretmen Yazdırma Merkezi",
      context.getString(R.string.printer_display_name),
    )
    assertEquals(
      "Ev Yazıcısı (Direkt Çıktı)",
      context.getString(R.string.printer_home_display_name),
    )
  }

  @Test
  fun `parseReleaseJson extracts apk asset from GitHub release payload`() {
    val json =
      """
      {
        "tag_name": "v1.0.12",
        "body": "Ev köprüsü eklendi.",
        "assets": [
          {
            "name": "yaz70-bulut-yazici-v1.0.12.apk",
            "size": 5242880,
            "browser_download_url": "https://github.com/meryigit70/yaz70-android/releases/download/v1.0.12/yaz70-bulut-yazici-v1.0.12.apk"
          }
        ]
      }
      """.trimIndent()

    val parsed = GitHubUpdateManager.parseReleaseJson(json)
    assertNotNull(parsed)
    assertEquals("v1.0.12", parsed?.tagName)
    assertEquals("1.0.12", parsed?.versionName)
    assertEquals("yaz70-bulut-yazici-v1.0.12.apk", parsed?.apkFileName)
    assertEquals(5242880L, parsed?.apkSizeBytes)
  }

  @Test
  fun `parseReleaseJson rejects non-github or insecure download urls`() {
    val json =
      """
      {
        "tag_name": "v1.0.12",
        "body": "Test",
        "assets": [
          {
            "name": "evil.apk",
            "size": 1000,
            "browser_download_url": "http://example.com/evil.apk"
          }
        ]
      }
      """.trimIndent()

    assertNull(GitHubUpdateManager.parseReleaseJson(json))
  }
}
