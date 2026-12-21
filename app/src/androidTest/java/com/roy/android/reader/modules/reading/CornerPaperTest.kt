package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CornerPaperTest {
  private val blankBook = object : Novel {
    override val chapters = List(3) { Chapter("", 0L, 1, 1, "") }
    override fun read(index: Int) = Section(" ", emptyList())
    override fun link(target: String) = null
    override fun image(key: String) = null
  }

  @Test
  fun curvedBackHidesTheUnderlyingShadowAtEveryCorner() = runBlocking(Dispatchers.Main) {
    val ready = CompletableDeferred<Unit>()
    val reader = ReaderView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      this.layout(0, 0, 382, 841)
      this.onLocation = { ready.complete(Unit) }
    }
    val frame = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    try {
      val style = ReadingStyle(mode = Mode.CURL, paper = Color.WHITE, ink = Color.WHITE, duration = 0)
      reader.bind(this, blankBook, Position(1), style)
      withTimeout(5.seconds) { ready.await() }
      for (right in listOf(true, false)) {
        for (bottom in listOf(true, false)) {
          reader.checkBend(frame, right, bottom)
        }
      }
    } finally {
      reader.close()
      frame.recycle()
    }
  }

  private fun ReaderView.checkBend(frame: Bitmap, right: Boolean, bottom: Boolean) {
    val down = SystemClock.uptimeMillis()
    fun touch(action: Int, x: Int, y: Int) {
      val px = if (right) { x } else { width - x }
      val py = if (bottom) { y } else { height - y }
      val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, px.toFloat(), py.toFloat(), 0)
      try {
        assertTrue(dispatchTouchEvent(event))
      } finally {
        event.recycle()
      }
    }
    fun shade(x: Int, y: Int) = Color.green(frame.getPixel(if (right) { x } else { width - 1 - x }, if (bottom) { y } else { height - 1 - y }))

    touch(MotionEvent.ACTION_DOWN, 381, 840)
    touch(MotionEvent.ACTION_MOVE, 55, 756)
    draw(Canvas(frame))
    touch(MotionEvent.ACTION_CANCEL, 55, 756)

    // The pull is (327, 85). Moving (-85, 327) along the crease keeps the same
    // lighting but crosses from the curved overhang into the reflected rectangle.
    val curved = shade(283, 340)
    val interior = shade(198, 667)
    assertTrue("Missing shadow outside the fold", shade(296, 340) < interior)
    assertTrue("Seam on curled paper ($right, $bottom): $curved vs $interior", 3 >= abs(curved - interior))
  }
}
