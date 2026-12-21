package com.roy.android.reader.modules.theme

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roy.android.reader.R
import com.roy.android.reader.launchPage
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.reader.ReaderMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeRevealLifecycleTest {
  @Test
  fun fullPageRevealCoversThePaletteAndBackdrop() {
    launchPage(ThemeActivity()).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val list = checkNotNull(view)
        val page = list.parent as ViewGroup
        val surface = page.children.single { R.id.theme_reveal_surface == it.id }
        assertNull(list.background)
        assertEquals(page.childCount - 1, page.indexOfChild(surface))
        assertFalse(page.clipToPadding)
        assertTrue(0 < page.width && 0 < page.height)
        assertEquals(0, surface.left)
        assertEquals(0, surface.top)
        assertEquals(page.width, surface.right)
        assertEquals(page.height, surface.bottom)
      }
    }
  }

  @Test
  fun previewPaintsTheNewBarWithoutChangingTheLivePageOrSavedOptions() {
    val activity = ThemeActivity()
    launchPage(activity).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val page = checkNotNull(view).parent as ViewGroup
        val slot = checkNotNull(activity.barSlot)
        val bounds = Rect()
        slot.getDrawingRect(bounds)
        page.offsetDescendantRectToMyCoords(slot, bounds)
        assertFalse(bounds.isEmpty)
        val options = activity.repo.options.value
        val label = activity.actionbar.subtitle
        val primary = options.palette(page.context).primary
        val target = if (Color.BLACK == primary) { Color.WHITE } else { Color.BLACK }
        val expected = options.withThemeColor(target).palette(page.context)
        val preview = activity.renderPreview(target).image
        assertEquals(page.width, preview.width)
        assertEquals(page.height, preview.height)
        assertEquals(expected.brand, preview.getPixel(bounds.left + 1, bounds.centerY()))
        if (0 < bounds.top) {
          assertEquals(expected.brand, preview.getPixel(bounds.centerX(), bounds.top - 1))
        }
        assertSame(options, activity.repo.options.value)
        assertEquals(label, activity.actionbar.subtitle)
      }
    }
  }

  @Test
  fun whiteThemeUsesTheTargetActionColorForTheWave() {
    val activity = ThemeActivity()
    launchPage(activity).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val target = activity.repo.options.value.withThemeColor(Color.WHITE).palette(checkNotNull(view).context)
        assertEquals(target.action, activity.renderPreview(Color.WHITE).waveColor)
      }
    }
  }

  @Test
  fun revealBuildsOnePreviewBeforeApplyingTheTheme() {
    launchPage(ThemeActivity()).use {
      onView(withId(R.id.theme_reveal_surface)).perform(object : ViewAction {
        override fun getConstraints() = isAssignableFrom(ViewGroup::class.java)
        override fun getDescription() = "Wait for the theme preview to finish"

        override fun perform(controller: UiController, view: View) {
          val reveal = ThemeReveal(view as ViewGroup)
          val origin = Point(view.width / 3, view.height / 4)
          val swatch = View(view.context)
          val animated = view.isHardwareAccelerated && ReaderMotion.enabled(view.context)
          val preview = TestPreview()
          val applied = mutableListOf<Int>()
          try {
            reveal.start(origin, animated, swatch, preview) { applied.add(Color.RED) }
            if (animated) {
              assertTrue(reveal.active)
              assertEquals(1, preview.calls)
              assertTrue(applied.isEmpty())
              reveal.start(origin, true, View(view.context), preview) { applied.add(Color.GREEN) }
              val deadline = SystemClock.uptimeMillis() + 10000L
              while (reveal.active) {
                if (SystemClock.uptimeMillis() >= deadline) {
                  throw AssertionError("The theme reveal did not finish")
                }
                controller.loopMainThreadForAtLeast(16L)
              }
            }
            assertEquals(if (animated) { 1 } else { 0 }, preview.calls)
            assertEquals(listOf(Color.RED), applied)
            assertScaleRestored(swatch)
          } finally {
            reveal.cancel()
          }
        }
      })
    }
  }

  @Test
  fun cancelledRevealCannotCommitOrBlockTheNextSelection() {
    launchPage(ThemeActivity()).use { scenario ->
      scenario.onActivity { host ->
        val page = host.window.decorView as ViewGroup
        val reveal = ThemeReveal(page)
        val origin = Point(page.width / 3, page.height / 4)
        val swatch = View(host)
        val applied = mutableListOf<Int>()
        if (page.isHardwareAccelerated && ReaderMotion.enabled(host)) {
          reveal.start(origin, true, swatch, TestPreview()) { applied.add(Color.RED) }
          assertTrue(reveal.active)
          assertTrue(applied.isEmpty())
          // Simulate cancelling between pulse frames without depending on the device's animation scale.
          swatch.let {
            it.scaleX = .9f
            it.scaleY = .9f
          }
          reveal.cancel()
          assertFalse(reveal.active)
          assertTrue(applied.isEmpty())
          assertScaleRestored(swatch)
        }
        val instant = TestPreview()
        reveal.start(origin, false, swatch, instant) { applied.add(Color.BLUE) }
        assertEquals(0, instant.calls)
        assertFalse(reveal.active)
        assertEquals(listOf(Color.BLUE), applied)
      }
    }
  }

  private fun assertScaleRestored(swatch: View) {
    assertEquals(1f, swatch.scaleX, 0f)
    assertEquals(1f, swatch.scaleY, 0f)
  }

  private class TestPreview : () -> ThemeSnapshot {
    var calls = 0
      private set

    override fun invoke(): ThemeSnapshot {
      ++calls
      return ThemeSnapshot(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888), Color.RED)
    }
  }
}
