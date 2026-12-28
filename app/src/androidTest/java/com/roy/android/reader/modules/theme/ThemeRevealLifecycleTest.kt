package com.roy.android.reader.modules.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.launchPage
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeRevealLifecycleTest {
  @Test
  fun previewSnapshotKeepsShadowsAndClipsTheMountainArt() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val context = instrumentation.targetContext
      val scheme = Appearance(Palette.seeds.first(), dark = false, wallpaper = false, eink = false)
      val colors = scheme.palette(context)
      val adapter = ThemePaletteAdapter(ThemePresenter(), scheme)
      val section = adapter.onCreateViewHolder(FrameLayout(context), ThemeRow.PREVIEW.ordinal).itemView as ViewGroup
      val heading = section.getChildAt(0) as TextView
      val preview = section.getChildAt(1) as ThemePreview
      section.measure(View.MeasureSpec.makeMeasureSpec(328.dpi, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
      section.layout(0, 0, section.measuredWidth, section.measuredHeight)
      assertEquals(context.getString(R.string.theme_preview), heading.text.toString())
      assertEquals(colors.primary, heading.currentTextColor)
      assertTrue(heading.bottom <= preview.top)

      val image = Bitmap.createBitmap(preview.width, preview.height, Bitmap.Config.ARGB_8888)
      try {
        preview.draw(Canvas(image))
        val card = preview.getChildAt(0)
        val fab = preview.getChildAt(1)
        assertEquals(colors.surface, image.getPixel(card.right - 1, card.bottom - 1))
        for (child in listOf(card, fab)) {
          val below = image.getPixel((child.left + child.right) / 2, child.bottom)
          assertTrue(Color.red(below) < Color.red(colors.surface))
        }
      } finally {
        image.recycle()
      }
    }
  }

  @Test
  fun deferredRevealKeepsTheOldPaperUntilPlaybackAndReleasesItOnCancel() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      lateinit var stage: FrameLayout
      scenario.onActivity { host ->
        stage = FrameLayout(host).apply {
          this.setBackgroundColor(Color.WHITE)
          this.addView(View(host), 24, 24)
        }
        host.addContentView(stage, FrameLayout.LayoutParams(160, 240))
      }
      InstrumentationRegistry.getInstrumentation().waitForIdleSync()
      scenario.onActivity {
        val reveal = ThemeReveal(stage)
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        fun paper(): Int {
          stage.draw(Canvas(pixel))
          return pixel.getPixel(0, 0)
        }
        try {
          for (retract in listOf(false, true)) {
            val previous = paper()
            val next = if (retract) { Color.WHITE } else { Color.BLACK }
            reveal.capture(stage.getChildAt(0), Color.BLUE, retract)
            stage.setBackgroundColor(next)
            assertEquals(stage.isHardwareAccelerated, reveal.waiting)
            assertEquals(if (stage.isHardwareAccelerated) { previous } else { next }, paper())
            reveal.play()
            assertFalse(reveal.waiting)
            // Pause before the first pre-draw, while the animation still has no animator.
            reveal.cancel()
            assertEquals(next, paper())
          }
        } finally {
          reveal.cancel()
          pixel.recycle()
          (stage.parent as ViewGroup).removeView(stage)
        }
      }
    }
  }

  @Test
  fun modeChangesReuseTheHostAndFinishWithOneScaledCheck() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val repo = instrumentation.targetContext.repo
    runBlocking { withTimeout(5.seconds) { repo.ready.first { it } } }
    val original = repo.options.value
    try {
      instrumentation.runOnMainSync {
        repo.configure(original.withDefaultTheme().change(PreferenceKeys.E_INK, false))
      }
      launchPage(ThemeActivity()).use { scenario ->
        lateinit var originalHost: LauncherActivity
        scenario.onActivity { originalHost = it }
        fun await(mode: AppearanceMode) {
          val deadline = SystemClock.elapsedRealtime() + 5000L
          do {
            var ready = false
            scenario.onActivity { host ->
              assertSame(originalHost, host)
              val group = host.findViewById<ModeButtons>(R.id.theme_modes) ?: return@onActivity
              val colors = host.appearance.value
              val actual = com.google.android.material.color.MaterialColors.getColor(host, androidx.appcompat.R.attr.colorPrimary, "Reader")
              val touch = android.util.TypedValue()
              assertTrue(host.theme.resolveAttribute(androidx.appcompat.R.attr.selectableItemBackgroundBorderless, touch, true))
              ready = actual == colors.primary && mode == repo.options.value.appearanceMode && AppearanceMode.entries.all { choice ->
                val button = group.getChildAt(choice.ordinal) as ModeButton
                val checked = choice == mode
                val fraction = if (checked) { 1f } else { 0f }
                button.isChecked == checked && fraction == button.fraction
              }
            }
            if (ready) {
              scenario.onActivity { host ->
                val slot = requireNotNull(host.current?.barSlot)
                val bar = host.findViewById<View>(R.id.bar)
                assertSame(slot, bar.parent)
                assertEquals(host.appearance.value.brand, (slot.background as ColorDrawable).color)
                assertEquals(host.appearance.value.brand, (bar.background as ColorDrawable).color)
                assertEquals(slot.bottom, host.findViewById<View>(R.id.theme_palette).top)
              }
              return
            }
            SystemClock.sleep(16L)
          } while (SystemClock.elapsedRealtime() < deadline)
          error("Mode failed to settle at $mode")
        }
        await(AppearanceMode.FOLLOW_SYSTEM)
        for (choice in listOf(AppearanceMode.LIGHT, AppearanceMode.DARK, AppearanceMode.LIGHT, AppearanceMode.FOLLOW_SYSTEM)) {
          scenario.onActivity { host ->
            val group = requireNotNull(host.findViewById<ModeButtons>(R.id.theme_modes))
            assertEquals(3, group.childCount)
            assertTrue(group.getChildAt(choice.ordinal).performClick())
          }
          await(choice)
        }
      }
    } finally {
      instrumentation.runOnMainSync { repo.configure(original) }
    }
  }
}
