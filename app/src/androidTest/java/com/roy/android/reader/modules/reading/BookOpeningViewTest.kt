package com.roy.android.reader.modules.reading

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.main.LauncherActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class BookOpeningViewTest {
  @Test
  fun repeatedBackCannotDismissTheCoverDuringPreparationOrClosing() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val finished = CountDownLatch(1)
      var completed = 0
      var handledDuringMotion = false
      lateinit var transition: BookTransition
      scenario.onActivity { activity ->
        val image = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
        val page = requireNotNull(activity.current)
        transition = BookTransition(page)
        transition.play(BookFrames.Page(image), {
          ++completed
          finished.countDown()
        }) { overlay ->
          overlay.prepare(image, Rect(8, 8, 40, 56), Color.WHITE, image)
          overlay.postOnAnimation {
            if (transition.active) {
              page.onBackPressedDispatcher.onBackPressed()
              handledDuringMotion = transition.active
            }
          }
          true
        }
        repeat(2) {
          page.onBackPressedDispatcher.onBackPressed()
          assertTrue(transition.active)
          assertEquals(0, completed)
        }
      }
      assertTrue(finished.await(5, TimeUnit.SECONDS))
      scenario.onActivity { activity ->
        if (com.roy.android.reader.reader.ReaderMotion.enabled(activity)) {
          assertTrue(handledDuringMotion)
        }
        assertFalse(transition.active)
        assertEquals(1, completed)
      }
    }
  }

  @Test
  fun backBeforePaginationKeepsTheShelfUntilStopAndFinishesOnce() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        val container = activity.window.findViewById<ViewGroup>(android.R.id.content)
        val count = container.childCount
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val shelf = BookFrames.Shelf(bitmap, bitmap, Rect(0, 0, 8, 8), container.width, container.height)
        var closed = 0
        val page = requireNotNull(activity.current)
        BookTransition(page).run {
          play(shelf, { error("Unexpected opening completion") }) {
            error("Pagination resumed after Back")
          }
          val overlay = container.getChildAt(count)
          assertTrue(overlay is BookOpeningView)
          assertTrue(reverseOpening { ++closed })
          assertTrue(reverseOpening { ++closed })
          onPause(page)
          assertEquals(1, closed)
          assertTrue(returning)
          assertSame(overlay, container.getChildAt(count))
          onStop(page)
          assertEquals(count, container.childCount)
          assertFalse(active)
          assertFalse(reverseOpening { ++closed })
          assertEquals(1, closed)
        }
      }
    }
  }

  @Test
  fun returnLeavesOnlyTheOriginalShelfAndItsShadow() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val overlay = openingView(instrumentation.targetContext)
      val frame = Bitmap.createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
      overlay.run {
        setBackgroundColor(Color.BLUE)
        render(.7f)
        render(0f)
        showShelf()
        draw(Canvas(frame))
        assertEquals(0f, elevation, 0f)
      }
      assertEquals(Color.BLUE, frame.getPixel(90, 215))
      assertEquals(Color.BLUE, frame.getPixel(210, 260))
    }
  }

  @Test
  fun handoffIsBoundToTheBookAndConsumedOnce() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
      val shelf = BookFrames.Shelf(bitmap, bitmap, Rect(0, 0, 8, 8), 8, 8)
      val key = BookFrames.put("a", shelf)
      val reader = ReadingActivity("a").apply {
        this.returnToCover = true
        this.frameKey = key
      }
      assertTrue(reader.args.getBoolean(BookOpening.EXTRA_RETURN_TO_COVER))
      assertNull(BookFrames.take(reader.args))
      assertNull(BookFrames.take("b", key))
      assertSame(shelf, BookFrames.take("a", key))
      assertNull(BookFrames.take("a", key))

      val page = BookFrames.Page(bitmap)
      val result = Bundle().apply { this.putString(PageArgs.BOOK, "a") }
      BookFrames.put(result, page)
      assertNull(BookFrames.take(Bundle(result).apply { this.putString(PageArgs.BOOK, "b") }))
      assertNull(BookFrames.take(Bundle().apply { this.putString(PageArgs.BOOK, "a") }))
      assertSame(page, BookFrames.take(Bundle(result)))
      assertNull(BookFrames.take(result))
    }
  }

  @Test
  fun closingMatchesOpeningFrameForFrameInReverse() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val opening = openingView(instrumentation.targetContext)
      val closing = openingView(instrumentation.targetContext)
      val expected = Bitmap.createBitmap(opening.width, opening.height, Bitmap.Config.ARGB_8888)
      val actual = Bitmap.createBitmap(closing.width, closing.height, Bitmap.Config.ARGB_8888)
      // Eighths keep complementary times exact on both sides of the spine.
      for (step in 0..8) {
        val elapsed = step / 8f
        expected.eraseColor(Color.TRANSPARENT)
        actual.eraseColor(Color.TRANSPARENT)
        opening.render(1f - elapsed)
        closing.render(elapsed, closing = true)
        opening.draw(Canvas(expected))
        closing.draw(Canvas(actual))
        assertTrue("Closing at $elapsed must match opening at ${1f - elapsed}", expected.sameAs(actual))
      }
    }
  }

  @Test
  fun coverExposesPaperBeforeItPassesTheSpine() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val overlay = openingView(instrumentation.targetContext)
      val frame = Bitmap.createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(frame)
      fun draw(fraction: Float) {
        frame.eraseColor(Color.TRANSPARENT)
        overlay.render(fraction)
        overlay.draw(canvas)
      }

      draw(0f)
      assertEquals(Color.GREEN, frame.getPixel(90, 215))
      draw(.4f)
      // The old camera projection filled the entire page with the enlarged cover here.
      assertTrue(128 < Color.green(frame.getPixel(60, 260)))
      assertEquals(0, Color.red(frame.getPixel(60, 260)))
      assertEquals(Color.WHITE, frame.getPixel(210, 225))
      assertEquals(Color.BLACK, frame.getPixel(210, 260))
      draw(.6f)
      val inside = frame.getPixel(8, 260)
      assertEquals(255, Color.alpha(inside))
      assertEquals(Color.red(inside), Color.green(inside))
      draw(1f)
      assertEquals(Color.WHITE, frame.getPixel(0, 0))
      assertEquals(Color.BLACK, frame.getPixel(200, 370))
      assertEquals(Color.WHITE, frame.getPixel(399, 799))
    }
  }

  private fun openingView(context: Context): BookOpeningView {
    val cover = Bitmap.createBitmap(100, 150, Bitmap.Config.ARGB_8888)
    cover.eraseColor(Color.GREEN)
    val content = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
    content.eraseColor(Color.WHITE)
    // A dark line on the page must already be visible while the green cover is still turning.
    Canvas(content).drawRect(0f, 350f, 400f, 390f, Paint())
    return BookOpeningView(context).apply {
      this.prepare(cover, Rect(40, 140, 140, 290), Color.WHITE, content)
      this.sizeTo(400, 800)
    }
  }

  private fun View.sizeTo(width: Int, height: Int) {
    measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    layout(0, 0, width, height)
  }
}
