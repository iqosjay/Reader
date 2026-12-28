package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.ReadingStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookmarkIconTest {
  private fun Drawable.hasInk(x: Int, y: Int): Boolean {
    val image = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    return try {
      setBounds(0, 0, 96, 96)
      draw(Canvas(image))
      0 < Color.alpha(image.getPixel(x, y))
    } finally {
      image.recycle()
    }
  }

  @Test
  fun dayNightActionShowsTheDestinationAndKeepsItsDrawable() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val context = instrumentation.targetContext
      val views = ReadingSurface(context)
      val icon = views.nightIcon.drawable as DayNightDrawable
      for (dark in listOf(false, true, false)) {
        views.renderNight(dark, ReadingStyle())
        assertSame(icon, views.nightIcon.drawable)
        assertEquals(context.getString(if (dark) { R.string.reader_day } else { R.string.reader_night }), views.nightLabel.text.toString())
        // The upper right of the sun is inside the transparent cutout of the moon.
        assertEquals(dark, icon.hasInk(56, 40))
        assertEquals(!dark, icon.hasInk(30, 66))
      }
    }
  }

  @Test
  fun interruptedBookmarkFillSettlesAtTheLatestState() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      BookmarkDrawable().run {
        setActive(true, true)
        setActive(false, true)
        jumpToCurrentState()
        assertTrue(!hasInk(48, 48))
        setActive(true, true)
        setVisible(false, false)
        setVisible(true, false)
        assertTrue(hasInk(48, 48))
      }
    }
  }

  @Test
  fun iconFollowsVisiblePageAndRemoval() = runBlocking(Dispatchers.Main) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val views = ReadingSurface(context)
    val reader = views.reader.apply {
      this.layout(0, 0, 1080, 2200)
    }
    // Two short chapters guarantee separate pages without touching the user's library.
    val novel = object : Novel {
      override val chapters = List(2) { Chapter("", 0L, 4, 4, "") }
      override fun read(index: Int) = Section("Page", emptyList())
      override fun link(target: String) = null
      override fun image(key: String) = null
    }

    suspend fun show(chapter: Int) {
      val ready = CompletableDeferred<Unit>()
      reader.onLocation = { ready.complete(Unit) }
      val position = Position(chapter)
      if (reader.pageReady) {
        reader.jump(position)
      } else {
        reader.bind(this, novel, position, ReadingStyle(spread = false))
      }
      withTimeout(5.seconds) { ready.await() }
    }

    val icon = views.bookmark.drawable as BookmarkDrawable
    fun checkIcon(filled: Boolean) {
      assertSame(icon, views.bookmark.drawable)
      assertTrue(icon.hasInk(24, 48))
      assertEquals(filled, icon.hasInk(48, 48))
      val action = if (filled) { R.string.remove_bookmark } else { R.string.add_bookmark }
      assertEquals(context.getString(action), views.bookmark.contentDescription)
      assertEquals(filled, views.bookmark.isSelected)
    }

    try {
      show(0)
      checkIcon(false)
      val first = requireNotNull(reader.excerpt()).start
      val second = Position(0, 2)
      // The database delivers newest first. Reflow may put both marks on this page.
      reader.setBookmarks(listOf(second, first))
      assertEquals(first, reader.visibleBookmark)
      checkIcon(true)
      reader.setBookmarks(listOf(second))
      assertEquals(second, reader.visibleBookmark)
      checkIcon(true)
      show(1)
      checkIcon(false)
      show(0)
      assertEquals(second, reader.visibleBookmark)
      checkIcon(true)
      reader.setBookmarks(emptyList())
      checkIcon(false)
    } finally {
      reader.close()
    }
  }
}
