package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
      this.setPadding(72, 24, 0, 24)
      this.layout(0, 0, 1200, 720)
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

  @Test
  fun arcPassesOverTheSpineAndUncoversItInBothDirections() = runBlocking(Dispatchers.Main) {
    val ready = CompletableDeferred<Unit>()
    val reader = ReaderView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      this.layout(0, 0, 1201, 720)
      this.onLocation = { ready.complete(Unit) }
    }
    val frame = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    val style = ReadingStyle(mode = Mode.ARC, spread = true, duration = 0, paper = Color.WHITE, ink = Color.WHITE)
    try {
      reader.bind(this, book, Position(2), style)
      withTimeout(5.seconds) { ready.await() }
      val canvas = Canvas(frame)
      reader.draw(canvas)
      val middle = frame.width / 2
      val spine = IntArray(frame.height) { y -> frame.getPixel(middle, y) }
      assertTrue("Missing center crease", Color.WHITE != spine[frame.height / 2])
      for (forward in listOf(true, false)) {
        val down = SystemClock.uptimeMillis()
        reader.touch(down, MotionEvent.ACTION_DOWN, .95f, forward)
        for (progress in listOf(.25f, .5f, .75f)) {
          reader.touch(down, MotionEvent.ACTION_MOVE, .95f - progress, forward)
          assertFalse("A key turn interrupted the drag", reader.turn(!forward))
          frame.eraseColor(Color.MAGENTA)
          reader.draw(canvas)
          val center = IntArray(frame.height) { y -> frame.getPixel(middle, y) }
          if (.25f == progress) {
            assertTrue("Spine drawn through moving paper", center.all { 245 < Color.red(it) })
          } else if (.75f == progress) {
            assertArrayEquals("Spine failed to reappear", spine, center)
          }
          checkRoll(frame, forward, progress)
        }
        reader.touch(down, MotionEvent.ACTION_CANCEL, .20f, forward)
        assertEquals(Position(2), reader.location)
        reader.draw(canvas)
        assertArrayEquals("Cancellation moved the spine", spine, IntArray(frame.height) { y -> frame.getPixel(middle, y) })
      }
    } finally {
      reader.close()
      frame.recycle()
    }
  }

  private fun checkRoll(frame: Bitmap, forward: Boolean, progress: Float) {
    val pixels = IntArray(frame.width)
    for (y in listOf(frame.height / 12, frame.height / 2, frame.height * 11 / 12)) {
      frame.getPixels(pixels, 0, pixels.size, 0, y, pixels.size, 1)
      assertTrue("Gap under the leaf at y=$y", pixels.all { Color.red(it) == Color.green(it) })
      if (!forward) {
        pixels.reverse()
      }
      // At mid-turn the free edge reaches the center, while the bend already
      // casts its own shadow well into the opposite half.
      val bend = ((1f - progress) * frame.width * .5f).toInt()
      val region = bend until bend + frame.width / 16
      assertTrue("Missing roll across the spine at $progress", region.any { 235 > Color.red(pixels[it]) })
      val edge = ((1f - progress) * frame.width).toInt()
      assertTrue("Missing free edge at $progress", (edge..edge + 3).any { 240 > Color.red(pixels[it]) })
    }
  }

  private fun ReaderView.touch(down: Long, action: Int, fraction: Float, forward: Boolean) {
    val x = width * if (forward) { fraction } else { 1f - fraction }
    val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, height * .5f, 0)
    try {
      assertTrue(dispatchTouchEvent(event))
    } finally {
      event.recycle()
    }
  }

  private fun ReaderView.drag(frame: Bitmap, mode: Mode, forward: Boolean, cancel: Boolean = false) {
    val down = SystemClock.uptimeMillis()
    // Compare the actual paper across a strip, independent of glyph metrics and footer time.
    fun sample(): IntArray {
      draw(Canvas(frame))
      return IntArray(width).also { frame.getPixels(it, 0, width, 0, height / 2, width, 1) }
    }
    val before = sample()
    touch(down, MotionEvent.ACTION_DOWN, .95f, forward)
    touch(down, MotionEvent.ACTION_MOVE, .80f, forward)
    val during = sample()
    val start = if (forward) { 0 } else { width * 3 / 4 }
    val end = start + width / 4
    assertFalse("No visible $mode drag", before.contentEquals(during))
    assertArrayEquals("Opposite leaf moved in $mode", before.copyOfRange(start, end), during.copyOfRange(start, end))
    if (cancel) {
      touch(down, MotionEvent.ACTION_CANCEL, .80f, forward)
      assertArrayEquals("Cancellation changed $mode spread", before, sample())
    } else {
      touch(down, MotionEvent.ACTION_MOVE, .25f, forward)
      touch(down, MotionEvent.ACTION_UP, .25f, forward)
    }
  }
}
