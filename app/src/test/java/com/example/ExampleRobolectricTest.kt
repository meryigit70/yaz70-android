package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `app and printer display names match configuration`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Yaz70 Bulut Yazıcı", context.getString(R.string.app_name))
    assertEquals(
      "Mustafa Öğretmen Yazdırma Merkezi",
      context.getString(R.string.printer_display_name),
    )
  }
}
