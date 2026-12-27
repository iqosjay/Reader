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
import com.roy.android.reader.database.PreferenceKeys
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
        val settings = object : ReadingContract.ISettings {
          override fun resize(delta: Int) {}
          override fun chooseSpacing(leading: Int, paragraph: Int, letter: Int) {}
          override fun choosePaper(index: Int) {}
          override fun chooseMode(mode: Mode) {}
        }
        val adapter = ReadingSettingsAdapter(settings)
        val initial = Options().change(PreferenceKeys.TURN_MODE, Mode.CURL.ordinal)
        assertFalse(adapter.render(initial, colors, false))
        val holder = adapter.onCreateViewHolder(FrameLayout(host), 1)
        adapter.onBindViewHolder(holder, 1)
        val page = holder.itemView as PlaybackPage
        // A holder may predate the handler or outlive it during teardown.
        var toggles = 0
        page.onSpeech?.invoke()
        adapter.onSpeech = { ++toggles }
        page.onSpeech?.invoke()
        adapter.onSpeech = null
        page.onSpeech?.invoke()
        assertEquals(1, toggles)
        assertTrue(page.curl.isSelected)
        assertEquals(colors.accent, page.curl.backgroundTintList?.defaultColor)
        assertEquals(Color.WHITE, page.curl.currentTextColor)
        assertEquals(host.getString(turnModes.getValue(Mode.SCROLL)), page.scroll.contentDescription)

        val changes = mutableListOf<Any>()
        val observer = object : RecyclerView.AdapterDataObserver() {
          override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
            assertEquals(1, positionStart)
            assertEquals(1, itemCount)
            changes.add(requireNotNull(payload))
          }
        }
        adapter.registerAdapterDataObserver(observer)
        val next = initial.change(PreferenceKeys.TURN_MODE, Mode.SCROLL.ordinal)
        assertTrue(adapter.render(initial.change(PreferenceKeys.TURN_MODE, Mode.SLIDE.ordinal), colors, false))
        assertTrue(adapter.render(next, colors, false))
        assertFalse(adapter.render(next, colors, false))
        adapter.unregisterAdapterDataObserver(observer)
        assertEquals(listOf(Mode.SLIDE, Mode.SCROLL), changes)
        adapter.onBindViewHolder(holder, 1, changes)
        assertTrue(page.scroll.isSelected)
        assertFalse(page.curl.isSelected)
        assertEquals(colors.accent, page.scroll.backgroundTintList?.defaultColor)

        assertFalse(adapter.render(next.change(PreferenceKeys.E_INK, true), colors, false))
        adapter.onBindViewHolder(holder, 1)
        assertFalse(page.scroll.isEnabled)
        assertTrue(page.instant.isSelected)
        assertEquals(colors.accent, page.instant.backgroundTintList?.defaultColor)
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
        // Retarget in the same frame so the indicator must still be at Curl.
        page.selectMode(Mode.INSTANT)
        assertTrue(page.instant.isSelected)
        page.selectMode(Mode.COVER)
        page.selectMode(Mode.COVER)
        assertTrue(page.cover.isSelected)
        assertFalse(page.instant.isSelected)
        if (ReaderMotion.enabled(host)) {
          val area = Rect()
          page.curl.getDrawingRect(area)
          page.offsetDescendantRectToMyCoords(page.curl, area)
          val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
          try {
            val canvas = Canvas(pixel)
            canvas.translate(-area.exactCenterX(), -(area.top + page.curl.insetTop + 2f))
            page.draw(canvas)
            assertEquals(colors.accent, pixel.getPixel(0, 0))
          } finally {
            pixel.recycle()
          }
        } else {
          assertEquals(colors.accent, page.cover.backgroundTintList?.defaultColor)
        }
        (page.parent as ViewGroup).removeView(page)
        assertEquals(colors.accent, page.cover.backgroundTintList?.defaultColor)
        assertEquals(colors.surface, page.instant.backgroundTintList?.defaultColor)
      }
    }
  }
}
