package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.view.children
import androidx.core.view.descendants
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.launchPage
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.repo
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
  fun galleryStartsWithPureWhiteAndKeepsTwelveDistinctPresets() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val presets = curatedThemes(context)
    assertEquals(12, presets.size)
    assertEquals(12, presets.map { it.primary }.distinct().size)
    assertEquals(Color.WHITE, presets.first().primary)
    assertEquals(context.getString(R.string.theme_snow), presets.first().name)
    assertTrue(presets.all { null == it.id && null == it.accent })
  }

  @Test
  fun tappingTheIconCommitsOnlyTheOppositeAppearance() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val repo = context.repo
    runBlocking { withTimeout(5.seconds) { repo.ready.first { it } } }
    val original = repo.options.value
    val target = AppearanceMode.toggle(original.palette(context).dark)
    try {
      launchPage(ThemeActivity()).use {
        onView(withId(R.id.theme_mode)).perform(click())
        val updated = runBlocking {
          withTimeout(10.seconds) { repo.options.first { it.appearanceMode == target } }
        }
        assertEquals(original.change(PreferenceKeys.THEME_MODE, target.value), updated)
        instrumentation.waitForIdleSync()
        onView(withId(R.id.theme_mode)).check(matches(isDisplayed()))
      }
    } finally {
      instrumentation.runOnMainSync { repo.configure(original) }
    }
  }

  @Test
  fun longPressOpensAllModesAndCancellingPreservesTheTheme() {
    val activity = ThemeActivity()
    launchPage(activity).use {
      val original = activity.repo.options.value
      onView(withId(R.id.theme_mode)).perform(longClick())
      for (mode in AppearanceMode.entries) {
        onView(withText(mode.label)).check(matches(isDisplayed()))
      }
      pressBack()
      onView(withId(R.id.theme_mode)).check(matches(isDisplayed()))
      assertEquals(original, activity.repo.options.value)
    }
  }

  @Test
  fun nightPreviewRepaintsTheBarAndShelfWithoutReplacingTheLiveButton() {
    val activity = ThemeActivity()
    launchPage(activity).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val list = checkNotNull(view) as RecyclerView
        val page = list.parent as ViewGroup
        val button = page.descendants.single { R.id.theme_mode == it.id } as ImageView
        val icon = button.drawable
        assertTrue(icon is DayNightDrawable)
        val options = activity.repo.options.value
        val current = options.palette(page.context)
        val mode = AppearanceMode.toggle(current.dark)
        val next = options.change(PreferenceKeys.THEME_MODE, mode.value).palette(page.context)
        val preview = activity.renderModePreview(next)
        assertEquals(next.background, preview.backgroundColor)
        val slot = checkNotNull(activity.barSlot)
        val bounds = Rect()
        slot.getDrawingRect(bounds)
        page.offsetDescendantRectToMyCoords(slot, bounds)
        preview.content.layoutExactly(page.width, page.height)
        assertEquals(next.brand, preview.content.sample(bounds.left + 1, bounds.centerY()))
        if (next.dark) {
          assertNull(preview.reverseFrom)
        } else {
          val source = checkNotNull(preview.reverseFrom)
          assertEquals(current.background, source.backgroundColor)
          source.content.layoutExactly(page.width, page.height)
          assertEquals(current.brand, source.content.sample(bounds.left + 1, bounds.centerY()))
        }
        assertFalse(preview.content.descendants.any { it is RecyclerView })
        val visible = list.children.count { it is ThemeBookshelfPreview && 0 < it.bottom && list.height > it.top }
        assertEquals(visible, preview.content.descendants.count { it is ThemeBookshelfPreview })
        val icons = listOfNotNull(preview.content, preview.reverseFrom?.content).map { layer ->
          layer.descendants.filterIsInstance<ImageView>().map { it.drawable }.filterIsInstance<DayNightDrawable>().single()
        }
        val live = icon as DayNightDrawable
        val initial = live.sunFraction
        val frame = checkNotNull(preview.onFrame)
        frame(60f)
        val expected = themeEasing(reverse = false).getInterpolation(if (next.dark) { .25f } else { .75f })
        assertEquals(expected, live.sunFraction, .0001f)
        assertTrue(icons.all { it !== live && it.sunFraction == live.sunFraction })
        frame(240f)
        assertEquals(if (next.dark) { 1f } else { 0f }, live.sunFraction, 0f)
        live.sunFraction = initial
        assertSame(icon, button.drawable)
        assertSame(options, activity.repo.options.value)
      }
    }
  }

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
        val layer = activity.renderPreview(ThemeChoice("Test", target))
        assertEquals(expected.background, layer.backgroundColor)
        val preview = layer.content
        preview.layoutExactly(page.width, page.height)
        assertNull(preview.background)
        assertFalse(preview.descendants.any { it is Actionbar || it is RecyclerView })
        assertEquals(expected.brand, preview.sample(bounds.left + 1, bounds.centerY()))
        if (0 < bounds.top) {
          assertEquals(expected.brand, preview.sample(bounds.centerX(), bounds.top - 1))
        }
        if (bounds.bottom < page.height - page.paddingBottom) {
          assertEquals(Color.TRANSPARENT, preview.sample(bounds.left + 1, bounds.bottom))
        }
        assertSame(options, activity.repo.options.value)
        assertEquals(label, activity.actionbar.subtitle)
      }
    }
  }

  private fun View.layoutExactly(w: Int, h: Int) {
    measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
    layout(0, 0, w, h)
  }

  private fun View.sample(x: Int, y: Int): Int {
    val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(pixel)
    canvas.translate(-x.toFloat(), -y.toFloat())
    draw(canvas)
    return pixel.getPixel(0, 0)
  }

  @Test
  fun onlyVisibleChecksAreReplacedAndTheOriginalSelectionIsUntouched() {
    launchPage(ThemeActivity()).use { scenario ->
      scenario.onActivity { host ->
        val choices = curatedThemes(host)
        val colors = host.repo.options.value.palette(host)
        val paletteAdapter = ThemePaletteAdapter({}, {}) { _, _ -> }
        paletteAdapter.render(choices, choices.first(), colors)
        val manager = GridLayoutManager(host, 2)
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
          override fun getSpanSize(position: Int) = if (paletteAdapter.isPreset(position)) { 1 } else { 2 }
        }
        val list = RecyclerView(host).apply {
          this.layoutManager = manager
          this.adapter = paletteAdapter
          this.itemAnimator = null
          this.layoutExactly(320.dpi, 360.dpi)
        }
        val first = (0 until paletteAdapter.itemCount).first { paletteAdapter.isPreset(it) }
        val original = checkNotNull(list.findViewHolderForAdapterPosition(first)).itemView
        val next = checkNotNull(list.findViewHolderForAdapterPosition(first + 1)).itemView
        fun changedCells(choice: ThemeChoice): List<View> {
          val layer = FrameLayout(host)
          val check = paletteAdapter.addPreviewRows(layer, list, colors, choice)
          layer.layoutExactly(list.width, list.height)
          if (choices[1] == choice) {
            val selected = checkNotNull(check)
            assertEquals(next.left, selected.left)
            assertEquals(next.right, selected.right)
          } else {
            assertNull(check)
          }
          return layer.descendants.filter { R.id.swatch_circle == it.id }.toList()
        }
        assertEquals(2, changedCells(choices[1]).size)
        assertTrue(original.isSelected)
        assertFalse(next.isSelected)
        assertTrue(changedCells(choices.first()).isEmpty())
        paletteAdapter.render(choices, choices.last(), colors)
        list.layoutExactly(320.dpi, 360.dpi)
        assertEquals(1, changedCells(choices[1]).size)
        list.adapter = null
      }
    }
  }

  @Test
  fun reverseRevealRetracesTheForwardCircle() {
    val forward = themeEasing(reverse = false)
    val backward = themeEasing(reverse = true)
    for (frame in 0..100) {
      val elapsed = frame / 100f
      val shrinking = 1f - backward.getInterpolation(elapsed)
      assertEquals(forward.getInterpolation(1f - elapsed), shrinking, .0001f)
    }
  }

  @Test
  fun waveLeavesTheRevealedGridUntinted() {
    val wave = ThemeWave(0f, 0f, 100f, Color.RED)
    val strip = Bitmap.createBitmap(100, 1, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(strip)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun frame(elapsed: Float): List<Int> {
      strip.eraseColor(Color.TRANSPARENT)
      wave.let {
        it.advance(elapsed)
        it.draw(canvas, paint)
      }
      return (0 until strip.width).map { Color.alpha(strip.getPixel(it, 0)) }
    }
    assertTrue(frame(0f).all { 0 == it })
    assertTrue(0 < frame(56f).first())
    val middle = frame(210f)
    assertEquals(0, middle.first())
    assertTrue(middle.max() in 1..51)
    assertTrue(frame(476f).all { 0 == it })
  }

  @Test
  fun whiteThemeUsesTheTargetActionColorForTheWave() {
    val activity = ThemeActivity()
    launchPage(activity).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val context = checkNotNull(view).context
        val target = activity.repo.options.value.withThemeColor(Color.WHITE).palette(context)
        assertEquals(target.action, activity.renderPreview(curatedThemes(context).first()).waveColor)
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
          val preview = TestPreview(view.context)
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
        var cancellations = 0
        val reveal = ThemeReveal(page) { ++cancellations }
        val origin = Point(page.width / 3, page.height / 4)
        val swatch = View(host)
        val applied = mutableListOf<Int>()
        if (page.isHardwareAccelerated && ReaderMotion.enabled(host)) {
          reveal.start(origin, true, swatch, TestPreview(host)) { applied.add(Color.RED) }
          assertTrue(reveal.active)
          assertTrue(applied.isEmpty())
          // Simulate cancelling between pulse frames without depending on the device's animation scale.
          swatch.let {
            it.scaleX = .9f
            it.scaleY = .9f
          }
          reveal.cancel()
          assertEquals(1, cancellations)
          assertFalse(reveal.active)
          assertTrue(applied.isEmpty())
          assertScaleRestored(swatch)
        }
        val instant = TestPreview(host)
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

  private class TestPreview(private val context: Context) : () -> ThemePreviewLayer {
    var calls = 0
      private set

    override fun invoke(): ThemePreviewLayer {
      ++calls
      return ThemePreviewLayer(FrameLayout(context), Color.RED)
    }
  }
}
