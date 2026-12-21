package com.roy.android.reader

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.modules.theme.ThemePresenter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemePaletteTest {
  @Test
  fun containsAllMaterialColors() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val entries = runBlocking { ThemePresenter().use { it.entries(context) } }
    val colors = entries.mapNotNull { it.color }
    assertEquals(21, entries.count { null == it.color })
    assertEquals(256, colors.size)
    assertEquals(256, colors.distinct().size)
    assertTrue(Color.BLACK in colors)
    assertTrue(Color.WHITE in colors)
  }
}
