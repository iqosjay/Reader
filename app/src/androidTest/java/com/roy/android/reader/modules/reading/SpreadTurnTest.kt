package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.PaperTexture
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpreadTurnTest {
  private val book = object : Novel {
    override val chapters = List(5) { Chapter("", 0L, 1, 1, "") }
    override fun read(index: Int) = Section(index.toString(), emptyList())
    override fun link(target: String) = null
    override fun image(key: String) = null
  }

  @Test
  fun landscapeTurnsKeepTheOppositeLeafStillAndAdvanceOneSpread() = runBlocking(Dispatchers.Main) {
    val reader = ReaderView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      setPadding(72, 24, 0, 24)
      layout(0, 0, 1200, 720)
    }
    val frame = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    try {
      for (mode in listOf(Mode.CURL, Mode.COVER, Mode.SLIDE, Mode.ARC)) {
        val ready = CompletableDeferred<Unit>()
        val style = ReadingStyle(mode = mode, spread = true, duration = 0, indent = 0, texture = PaperTexture.Bundled(R.drawable.paper_parchment))
        reader.onLocation = { ready.complete(Unit) }
        reader.bind(this, book, Position(), style)
        withTimeout(5.seconds) { ready.await() }
        reader.run {
          drag(frame, mode, forward = true, cancel = true)
          assertEquals(Position(), location)
          drag(frame, mode, forward = true)
          assertEquals(Position(2), location)
          drag(frame, mode, forward = false, cancel = true)
          assertEquals(Position(2), location)
          drag(frame, mode, forward = false)
          assertEquals(Position(), location)
          assertFalse(turn(false))
          assertTrue(turn(true))
          assertTrue(turn(true))
          assertEquals(Position(4), location)
          assertTrue(atEnd)
          assertFalse(turn(true))
          assertTrue(turn(false))
          assertEquals(Position(2), location)
        }
      }
    } finally {
      reader.close()
      frame.recycle()
    }
  }

  private fun ReaderView.drag(frame: Bitmap, mode: Mode, forward: Boolean, cancel: Boolean = false) {
    val down = SystemClock.uptimeMillis()
    fun touch(action: Int, fraction: Float) {
      val x = width * if (forward) fraction else 1f - fraction
      val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, height * .5f, 0)
      try {
        assertTrue(dispatchTouchEvent(event))
      } finally {
        event.recycle()
      }
    }

    // Compare the actual paper across a strip, independent of glyph metrics and footer time.
    fun sample(): IntArray {
      draw(Canvas(frame))
      return IntArray(width).also { frame.getPixels(it, 0, width, 0, height / 2, width, 1) }
    }
    val before = sample()
    touch(MotionEvent.ACTION_DOWN, .95f)
    touch(MotionEvent.ACTION_MOVE, .80f)
    val during = sample()
    val start = if (forward) 0 else width * 3 / 4
    val end = start + width / 4
    assertFalse("No visible $mode drag", before.contentEquals(during))
    assertArrayEquals("Opposite leaf moved in $mode", before.copyOfRange(start, end), during.copyOfRange(start, end))
    if (cancel) {
      touch(MotionEvent.ACTION_CANCEL, .80f)
      assertArrayEquals("Cancellation changed $mode spread", before, sample())
    } else {
      touch(MotionEvent.ACTION_MOVE, .25f)
      touch(MotionEvent.ACTION_UP, .25f)
    }
  }
}
