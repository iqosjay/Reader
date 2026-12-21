package com.roy.android.reader.modules.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.theme.Palette
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeImageColorsTest {
  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
  private val book = Book("04".repeat(32), "test.txt", "Title", "Author", "UTF-8", 1)

  @Test
  fun gallerySamplesLargeImagesAndKeepsDistinctAccent() = withFile { file ->
    writeImage(file, 1280, 640) {
      drawColor(Color.BLUE)
      drawRect(0f, 0f, 320f, 640f, Paint().apply { this.color = Color.RED })
    }
    assertEquals(Color.BLUE to Color.RED, ThemeImageColors.fromImage(context, file.toUri()))
  }

  @Test
  fun transparentPixelsDoNotBecomeBlackAndSingleColorsGetACuratedAccent() = withFile { file ->
    writeImage(file, 80, 80) {
      drawRect(32f, 32f, 48f, 48f, Paint().apply { this.color = Color.GREEN })
    }
    assertEquals(Color.GREEN to Palette.accent(context, Color.GREEN), ThemeImageColors.fromImage(context, file.toUri()))
    writeImage(file, 80, 80) {}
    assertNull(ThemeImageColors.fromImage(context, file.toUri()))
  }

  @Test
  fun centerCropUsesOnlyTheVisibleBookCover() = withFile { file ->
    writeImage(file, 150, 60) {
      drawColor(Color.RED)
      drawRect(55f, 0f, 95f, 60f, Paint().apply { this.color = Color.BLUE })
    }
    val expected = Color.BLUE to Palette.accent(context, Color.BLUE)
    assertEquals(expected, ThemeImageColors.fromCover(context, book, file))
  }

  @Test
  fun unusableImagesAreRejectedAndBookCoversUseTheShelfTone() = withFile { file ->
    file.writeText("not an image")
    val primary = book.coverColor(context)
    val expected = primary to Palette.accent(context, primary)
    assertNull(ThemeImageColors.fromImage(context, file.toUri()))
    assertEquals(expected, ThemeImageColors.fromCover(context, book, file))
    file.delete()
    assertNull(ThemeImageColors.fromImage(context, file.toUri()))
    assertEquals(expected, ThemeImageColors.fromCover(context, book, file))
  }

  private fun withFile(block: suspend (File) -> Unit) = runBlocking {
    val file = File.createTempFile("palette", ".png", context.cacheDir)
    try {
      block(file)
    } finally {
      file.delete()
    }
  }

  private fun writeImage(file: File, width: Int, height: Int, draw: Canvas.() -> Unit) {
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
      Canvas(image).draw()
      file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally {
      image.recycle()
    }
  }
}
