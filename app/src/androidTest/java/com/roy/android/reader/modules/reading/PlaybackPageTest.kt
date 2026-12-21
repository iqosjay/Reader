package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.database.Options
import com.roy.android.reader.databinding.ReadingPlaybackBinding
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.settings.turnModes
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaybackPageTest {
  private val colors = SheetColors(Color.WHITE, Color.BLACK, Color.BLUE)

  @Test
  fun modeChangesOnlyNotifyPlaybackAndBindTheLatestSelection() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val adapter = ReadingSettingsAdapter({}, {}, {}, {}, {}, {})
        val initial = Options().change("mode", Mode.CURL.ordinal)
        assertFalse(adapter.render(initial, colors, false))
        val holder = adapter.onCreateViewHolder(FrameLayout(host), 1)
        adapter.onBindViewHolder(holder, 1)
        val page = holder.itemView as PlaybackPage
        val buttons = ReadingPlaybackBinding.bind(page.getChildAt(0))
        assertTrue(buttons.curl.isSelected)
        assertEquals(colors.ink, buttons.curl.backgroundTintList?.defaultColor)
        assertEquals(host.getString(turnModes.getValue(Mode.SCROLL)), buttons.scroll.contentDescription)

        val changes = mutableListOf<Any>()
        val observer = object : RecyclerView.AdapterDataObserver() {
          override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
            assertEquals(1, positionStart)
            assertEquals(1, itemCount)
            changes.add(requireNotNull(payload))
          }
        }
        adapter.registerAdapterDataObserver(observer)
        val next = initial.change("mode", Mode.SCROLL.ordinal)
        assertTrue(adapter.render(initial.change("mode", Mode.SLIDE.ordinal), colors, false))
        assertTrue(adapter.render(next, colors, false))
        assertFalse(adapter.render(next, colors, false))
        adapter.unregisterAdapterDataObserver(observer)
        assertEquals(listOf(Mode.SLIDE, Mode.SCROLL), changes)
        adapter.onBindViewHolder(holder, 1, changes)
        assertTrue(buttons.scroll.isSelected)
        assertFalse(buttons.curl.isSelected)
        assertEquals(colors.ink, buttons.scroll.backgroundTintList?.defaultColor)

        assertFalse(adapter.render(next.change("eink", true), colors, false))
        adapter.onBindViewHolder(holder, 1)
        assertFalse(buttons.scroll.isEnabled)
        assertTrue(buttons.instant.isSelected)
        assertEquals(colors.ink, buttons.instant.backgroundTintList?.defaultColor)
      }
    }
  }

  @Test
  fun retargetAcrossRowsUsesTheVisibleFillAndDetachingSettlesIt() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      lateinit var page: PlaybackPage
      scenario.onActivity { host ->
        page = PlaybackPage(host)
        page.render(SettingsPage(1, Options(), colors, false), Mode.CURL)
        host.addContentView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
      }
      InstrumentationRegistry.getInstrumentation().waitForIdleSync()
      scenario.onActivity { host ->
        val buttons = ReadingPlaybackBinding.bind(page.getChildAt(0))
        // Retarget in the same frame so the indicator must still be at Curl.
        page.selectMode(Mode.INSTANT)
        assertTrue(buttons.instant.isSelected)
        page.selectMode(Mode.COVER)
        page.selectMode(Mode.COVER)
        assertTrue(buttons.cover.isSelected)
        assertFalse(buttons.instant.isSelected)
        if (ReaderMotion.enabled(host)) {
          val area = Rect()
          buttons.curl.getDrawingRect(area)
          page.offsetDescendantRectToMyCoords(buttons.curl, area)
          val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
          try {
            val canvas = Canvas(pixel)
            canvas.translate(-area.exactCenterX(), -(area.top + buttons.curl.insetTop + 2f))
            page.draw(canvas)
            assertEquals(colors.ink, pixel.getPixel(0, 0))
          } finally {
            pixel.recycle()
          }
        } else {
          assertEquals(colors.ink, buttons.cover.backgroundTintList?.defaultColor)
        }
        (page.parent as ViewGroup).removeView(page)
        assertEquals(colors.ink, buttons.cover.backgroundTintList?.defaultColor)
        assertEquals(colors.surface, buttons.instant.backgroundTintList?.defaultColor)
      }
    }
  }
}
