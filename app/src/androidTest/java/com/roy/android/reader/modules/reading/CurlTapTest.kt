package com.roy.android.reader.modules.reading

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CurlTapTest {
  private val book = object : Novel {
    override val chapters = List(6) { Chapter("", 0L, 1, 1, "") }
    override fun read(index: Int) = Section(" ", emptyList())
    override fun link(target: String) = null
    override fun image(key: String) = null
  }

  @Test
  fun tapsCurlOnePageInBothDirections() = verifyTaps(spread = false)

  @Test
  fun tapsCurlOneSpreadInBothDirections() = verifyTaps(spread = true)

  private fun verifyTaps(spread: Boolean) = runBlocking(Dispatchers.Main) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val enabled = if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
      ValueAnimator.areAnimatorsEnabled()
    } else {
      0f < Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    assumeTrue("An intermediate frame requires system animations", enabled)

    val ready = CompletableDeferred<Unit>()
    val reader = ReaderView(context).apply {
      this.layout(0, 0, if (spread) { 1200 } else { 720 }, if (spread) { 720 } else { 1200 })
      this.onLocation = { ready.complete(Unit) }
    }
    val style = ReadingStyle(mode = Mode.CURL, spread = spread, duration = 500, paper = Color.WHITE, ink = Color.WHITE)
    val strip = Bitmap.createBitmap(reader.width, 1, Bitmap.Config.ARGB_8888)
    try {
      reader.bind(this, book, Position(), style)
      withTimeout(5.seconds) { ready.await() }
      val next = Position(if (spread) { 2 } else { 1 })
      reader.run {
        tap(strip, .9f, .5f, next)
        tap(strip, .1f, .5f, Position())
        tap(strip, .9f, .2f, next)
        tap(strip, .1f, .8f, Position())
      }
    } finally {
      reader.close()
      strip.recycle()
    }
  }

  private suspend fun ReaderView.tap(strip: Bitmap, x: Float, y: Float, target: Position) {
    val canvas = Canvas(strip)
    canvas.translate(0f, -height * .5f)
    val pixels = IntArray(width)
    fun sample(): IntArray {
      draw(canvas)
      strip.getPixels(pixels, 0, width, 0, 0, width, 1)
      return pixels
    }

    // Ignore the fixed binding and compare the blank sheet against its own resting frame.
    val resting = sample().copyOf()
    val radius = if (width > height) { 12.dpi + 1 } else { 0 }
    val spine = width / 2 - radius until width / 2 + radius
    val changes = mutableListOf<Position>()
    onLocation = { changes.add(it) }
    val down = SystemClock.uptimeMillis()
    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
      val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, width * x, height * y, 0)
      try {
        assertTrue(dispatchTouchEvent(event))
      } finally {
        event.recycle()
      }
    }

    var sawFold = false
    withTimeout(10.seconds) {
      while (changes.isEmpty()) {
        awaitFrame()
        if (changes.isEmpty() && !sawFold) {
          sample()
          sawFold = pixels.indices.any { it !in spine && 10 < Color.red(resting[it]) - Color.red(pixels[it]) }
        }
      }
      awaitFrame()
    }
    assertTrue("Tap at ($x, $y) skipped the curl", sawFold)
    assertEquals(listOf(target), changes)
    assertEquals(target, location)
    assertArrayEquals("A shadow remained after the turn", resting, sample())
  }
}
