package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingModeChangeTest {
  @Test
  fun pagedModesReuseTheVisibleSpread() = withReader(1200, 720) {
    val original = body()
    for (mode in listOf(Mode.CURL, Mode.ARC, Mode.INSTANT, Mode.SLIDE, Mode.COVER, Mode.COVER)) {
      reader.updateTurnMode(mode)
      assertTrue(reader.pageReady)
      assertArrayEquals(mode.name, original, body())
      settle()
      assertEquals(1, reads.get())
    }
  }

  @Test
  fun portraitScrollRoundTripKeepsTheAnchorAndCachedText() = withReader(720, 1200) {
    val original = body()
    reader.updateTurnMode(Mode.SCROLL)
    body()
    settle()
    assertFalse("Scroll did not align the bookmarked line", original.contentEquals(body()))
    reader.updateTurnMode(Mode.ARC)
    settle()
    assertArrayEquals(original, body())
    assertEquals(1, reads.get())
  }

  @Test
  fun landscapeKeepsTheLastFrameUntilTheNewColumnsAreReady() = withReader(1200, 720) {
    val original = body()
    assertTrue(hasSpine())
    duringReflow(Mode.SCROLL) {
      assertArrayEquals(original, body())
    }
    val single = body()
    assertFalse(hasSpine())
    duringReflow(Mode.SLIDE) {
      assertArrayEquals(single, body())
    }
    assertArrayEquals(original, body())
  }

  @Test
  fun aLateScrollLayoutCannotReplaceTheReselectedSpread() = withReader(1200, 720) {
    val original = body()
    duringReflow(Mode.SCROLL) {
      reader.run {
        updateTurnMode(Mode.CURL)
        updateTurnMode(Mode.ARC)
      }
      assertArrayEquals(original, body())
    }
    assertArrayEquals(original, body())
    assertTrue(hasSpine())
  }

  @Test
  fun changingModeDuringAJumpUsesTheNewAnchorAndTheLatestWidth() = withReader(1200, 720) {
    val original = body()
    duringReflow(Mode.SCROLL) {
      anchor = Position(0, 1200)
      reader.run {
        setBookmarks(listOf(anchor))
        jump(anchor)
        updateTurnMode(Mode.ARC)
      }
    }
    assertFalse(original.contentEquals(body()))
    assertTrue(hasSpine())
  }

  private fun withReader(width: Int, height: Int, test: suspend Fixture.() -> Unit) = runBlocking(Dispatchers.Main) {
    withTimeout(10.seconds) {
      Fixture(this, width, height).run {
        try {
          val style = ReadingStyle(mode = Mode.COVER, duration = 0, paper = Color.WHITE, ink = Color.BLACK, indent = 0)
          reader.let {
            it.bind(owner, this, anchor, style)
            it.setBookmarks(listOf(anchor))
          }
          settle()
          test()
        } finally {
          reader.close()
          frame.recycle()
        }
      }
    }
  }

  private class Fixture(val owner: CoroutineScope, pageWidth: Int, pageHeight: Int) : Novel {
    private val text = (1..200).joinToString("\n") { "Line $it" }
    override val chapters = listOf(Chapter("", 0L, text.length, text.length, ""))
    var anchor = Position(0, text.indexOf('\n') + 4)
    val reads = AtomicInteger()
    val frame = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
    val reader = ReaderView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      this.layout(0, 0, frame.width, frame.height)
      this.onError = { throw AssertionError(it) }
      this.onLocation = { assertEquals(anchor, it) }
    }

    @Volatile
    private var onRead: (() -> Unit)? = null

    override fun read(index: Int): Section {
      reads.incrementAndGet()
      onRead?.invoke()
      return Section(text, emptyList())
    }

    override fun link(target: String) = null
    override fun image(key: String) = null

    suspend fun settle() {
      // Only the reader launches children in this scope, including cancelled loads still unwinding.
      owner.coroutineContext.job.children.toList().joinAll()
      reader.run {
        assertTrue(pageReady)
        assertEquals(anchor, location)
        assertEquals(anchor, visibleBookmark)
      }
    }

    suspend fun duringReflow(mode: Mode, checkFrame: () -> Unit) {
      val started = CompletableDeferred<Unit>()
      val release = CountDownLatch(1)
      onRead = {
        started.complete(Unit)
        check(release.await(5, TimeUnit.SECONDS))
      }
      try {
        reader.updateTurnMode(mode)
        started.await()
        checkFrame()
      } finally {
        onRead = null
        release.countDown()
      }
      settle()
    }

    fun body(): IntArray = frame.run {
      eraseColor(Color.WHITE)
      reader.draw(Canvas(this))
      // Ignore the footer clock and require actual ink, even when the spine is visible.
      val rows = height / 3
      val pixels = IntArray(width * rows)
      getPixels(pixels, 0, width, 0, rows, width, rows)
      assertTrue("Missing text", pixels.any { 96 > Color.red(it) })
      pixels
    }

    fun hasSpine() = Color.WHITE != frame.getPixel(frame.width / 2, 0)
  }
}
