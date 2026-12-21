package com.roy.android.reader.modules.theme

import android.graphics.Color
import android.graphics.Point
import android.view.ViewGroup
import androidx.core.view.children
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roy.android.reader.R
import com.roy.android.reader.launchPage
import com.roy.android.reader.reader.ReaderMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeRevealLifecycleTest {
  @Test
  fun fullPageRevealStaysBehindTheTransparentPalette() {
    launchPage(ThemeActivity()).use {
      onView(withId(R.id.theme_palette)).check { view, error ->
        if (null != error) {
          throw error
        }
        val list = checkNotNull(view)
        val page = list.parent as ViewGroup
        val surface = page.children.single { R.id.theme_reveal_surface == it.id }
        assertNull(list.background)
        assertTrue(page.indexOfChild(surface) < page.indexOfChild(list))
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
  fun cancelledRevealCannotCommitOrBlockTheNextSelection() {
    launchPage(ThemeActivity()).use { scenario ->
      scenario.onActivity { host ->
        val page = host.window.decorView as ViewGroup
        val reveal = ThemeReveal(page)
        val origin = Point(page.width / 3, page.height / 4)
        val applied = mutableListOf<Int>()
        if (page.isHardwareAccelerated && ReaderMotion.enabled(host)) {
          reveal.start(Color.RED, origin, true) { applied.add(Color.RED) }
          assertTrue(reveal.active)
          reveal.start(Color.GREEN, origin, true) { applied.add(Color.GREEN) }
          assertTrue(applied.isEmpty())
          reveal.cancel()
          assertFalse(reveal.active)
          assertTrue(applied.isEmpty())
        }
        reveal.start(Color.BLUE, origin, false) { applied.add(Color.BLUE) }
        assertFalse(reveal.active)
        assertEquals(listOf(Color.BLUE), applied)
      }
    }
  }
}
