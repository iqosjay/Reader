package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.readingStyle
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.PaperTexture
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.repo
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ParchmentTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val parchment = Options().withPaper(5)

  @Test
  fun parchmentPairsBrownInkWithPaperAndHonorsOverrides() {
    context.repo.run {
      val bundled = PaperTexture.Bundled(R.drawable.paper_parchment)
      readingStyle(parchment).let {
        assertEquals(0xff3d3428.toInt(), it.ink)
        assertEquals(0xfff1daa7.toInt(), it.paper)
        assertEquals(bundled, it.texture)
      }
      val ink = 0xff233445.toInt()
      readingStyle(parchment.change(PreferenceKeys.CUSTOM_INK, ink)).let {
        assertEquals(ink, it.ink)
        assertEquals(bundled, it.texture)
      }
      assertEquals(bundled, readingStyle(parchment.change(PreferenceKeys.EYE_CARE, true)).texture)
      val imported = parchment.change(PreferenceKeys.TEXTURE, 123L)
      assertEquals(PaperTexture.Imported(texture), readingStyle(imported).texture)
      assertEquals(bundled, readingStyle(imported.restoreTheme(parchment)).texture)
      assertNull(readingStyle(parchment.change(PreferenceKeys.READING_NIGHT, true)).texture)
      assertNull(readingStyle(parchment.change(PreferenceKeys.E_INK, true)).texture)
      assertNull(readingStyle(parchment.change(PreferenceKeys.CUSTOM_PAPER, -1)).texture)
    }
  }

  @Test
  fun firstReadyPageShowsGrainAndSwitchingBackClearsIt() = runBlocking(Dispatchers.Main) {
    // A blank chapter keeps text and page decorations out of the sampled area.
    val novel = object : Novel {
      override val chapters = listOf(Chapter("", 0L, 1, 1, ""))
      override fun read(index: Int) = Section(" ", emptyList())
      override fun link(target: String) = null
      override fun image(key: String) = null
    }
    val reader = ReaderView(context).apply { this.layout(0, 0, 480, 960) }
    val frame = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    suspend fun centerColors(options: Options): Set<Int> {
      val ready = CompletableDeferred<Unit>()
      reader.onLocation = { ready.complete(Unit) }
      reader.bind(this, novel, Position(), context.repo.readingStyle(options))
      withTimeout(5.seconds) { ready.await() }
      assertTrue(reader.pageReady)
      reader.draw(Canvas(frame))
      val pixels = IntArray(32 * 32)
      frame.getPixels(pixels, 0, 32, frame.width / 2 - 16, frame.height / 2 - 16, 32, 32)
      return pixels.toSet()
    }
    try {
      assertTrue(1 < centerColors(parchment).size)
      val plain = parchment.withPaper(0)
      assertEquals(setOf(context.repo.readingStyle(plain).paper), centerColors(plain))
    } finally {
      reader.close()
      frame.recycle()
    }
  }
}
