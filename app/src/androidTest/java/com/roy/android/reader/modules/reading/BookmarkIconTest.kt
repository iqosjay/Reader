package com.roy.android.reader.modules.reading

import android.view.LayoutInflater
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.databinding.ActivityReadingBinding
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
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookmarkIconTest {
  @Test
  fun iconFollowsVisiblePageAndRemoval() = runBlocking(Dispatchers.Main) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val owner = object : LifecycleOwner {
      override val lifecycle = LifecycleRegistry(this)
    }
    val model = ReadingViewModel()
    val views = ActivityReadingBinding.inflate(LayoutInflater.from(context)).apply {
      this.lifecycleOwner = owner
      this.vm = model
    }
    val reader = views.reader.apply {
      this.onBookmarkChanged = { model.bookmarked.value = it }
      layout(0, 0, 1080, 2200)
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

    suspend fun checkIcon(filled: Boolean) {
      yield()
      views.executePendingBindings()
      val icon = if (filled) R.string.icon_bookmark_filled else R.string.icon_bookmark
      assertEquals(context.getString(icon), views.bookmark.text.toString())
      assertEquals(filled, views.bookmark.isSelected)
    }

    try {
      owner.lifecycle.currentState = Lifecycle.State.STARTED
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
      views.unbind()
      owner.lifecycle.currentState = Lifecycle.State.DESTROYED
    }
  }
}
