package com.roy.android.reader.modules.reading

import android.graphics.RectF
import android.os.SystemClock
import android.util.TypedValue
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextSelectionTest {
  @Test
  fun longPressKeepsSelectionForHandleDragAndConsumesDismissalTap() {
    val passage = "甲乙丙丁\n戊己庚辛"
    val novel = object : Novel {
      override val chapters = List(2) { Chapter("", 0L, passage.toByteArray().size, passage.length, "") }
      override fun read(index: Int) = Section(passage, emptyList())
      override fun link(target: String) = null
      override fun image(key: String) = null
    }
    val style = ReadingStyle(top = 72, indent = 0, leading = 0, paragraph = 0, justify = false, spread = false, duration = 0)
    val ready = CountDownLatch(1)
    lateinit var reader: ReaderView
    var menuClicks = 0
    var downTime = 0L

    fun touch(action: Int, x: Float, y: Float) {
      val now = SystemClock.uptimeMillis()
      if (MotionEvent.ACTION_DOWN == action) {
        downTime = now
      }
      val event = MotionEvent.obtain(downTime, now, action, x, y, 0)
      try {
        assertTrue(reader.dispatchTouchEvent(event))
      } finally {
        event.recycle()
      }
    }

    // A real window is required for long presses. Keep the test book out of the library.
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val dp = host.resources.displayMetrics.density
        reader = ReaderView(host).apply {
          this.onLocation = { ready.countDown() }
          setClickAction { ++menuClicks }
        }
        host.addContentView(reader, FrameLayout.LayoutParams((320 * dp).roundToInt(), (480 * dp).roundToInt()))
        reader.bind(host.lifecycleScope, novel, Position(), style)
      }
      try {
        assertTrue("Reader did not paginate", ready.await(5, TimeUnit.SECONDS))
        // The center normally opens controls and the right edge advances to the next chapter.
        for (zone in listOf(.5f, .9f)) {
          val pressed = CountDownLatch(1)
          val end = RectF()
          var actionsVisible = false
          var x = 0f
          var y = 0f
          scenario.onActivity { host ->
            val metrics = host.resources.displayMetrics
            val em = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, style.size.toFloat(), metrics)
            x = style.left * metrics.density + em * .5f
            y = style.top * metrics.density + em * .6f
            reader.onTextSelectionChanged = { selection, first, last ->
              actionsVisible = null != first && null != last
              if (null != last) {
                end.set(last)
              }
              if (null != selection && !actionsVisible) {
                pressed.countDown()
              }
            }
            touch(MotionEvent.ACTION_DOWN, x, y)
          }
          val timeout = ViewConfiguration.getLongPressTimeout() + 2000L
          assertTrue("Long press did not start selection", pressed.await(timeout, TimeUnit.MILLISECONDS))
          scenario.onActivity {
            assertFalse(actionsVisible)
            touch(MotionEvent.ACTION_UP, x, y)
            assertEquals("甲", reader.textSelection?.text)
            assertTrue(actionsVisible)

            val targetX = end.right + end.width() * 2f
            val targetY = end.bottom + end.height()
            touch(MotionEvent.ACTION_DOWN, end.right, end.bottom)
            touch(MotionEvent.ACTION_MOVE, targetX, targetY)
            assertFalse(actionsVisible)
            touch(MotionEvent.ACTION_UP, targetX, targetY)
            assertTrue(actionsVisible)
            val selected = requireNotNull(reader.textSelection)
            assertEquals(Position(), selected.start)
            assertTrue(selected.text.startsWith("甲乙丙丁\n戊"))
            assertEquals(passage.substring(0, selected.end), selected.text)

            touch(MotionEvent.ACTION_DOWN, reader.width * zone, reader.height * .5f)
            touch(MotionEvent.ACTION_UP, reader.width * zone, reader.height * .5f)
            assertNull(reader.textSelection)
            assertFalse(actionsVisible)
            assertEquals(Position(), reader.location)
            assertEquals(0, menuClicks)
          }
        }
      } finally {
        scenario.onActivity { reader.close() }
      }
    }
  }
}
