package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AR Creator Studio", appName)
  }

  @Test
  fun `test database instance and script library dao`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = com.alaminitbd.onecreatorsoft.data.AppDatabase.getDatabase(context)
    org.junit.Assert.assertNotNull(db)
    org.junit.Assert.assertNotNull(db.scriptLibraryDao())
  }
}
