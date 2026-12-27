package com.roy.android.reader.modules.library

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.View
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.detail.BookDetailAdapter
import com.roy.android.reader.modules.detail.BookDetailRowView
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.widgets.BookCover
import kotlin.math.abs
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookListLayoutTest {
  @Test
  fun shelfAndHistoryAlignToBothCoverEdges() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val base = instrumentation.targetContext
      for (scale in listOf(1f, 2f)) {
        val config = Configuration(base.resources.configuration).apply { this.fontScale = scale }
        val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_Reader)
        val targetWidth = 320.dpi
        for (history in listOf(false, true)) {
          BookRowView(context).run {
            label.text = context.getString(R.string.book_title).repeat(32)
            author.text = context.getString(R.string.unknown_author).repeat(32)
            format.setText(R.string.format_epub)
            detail.let {
              it.text = "2026/12/16 14:05"
              it.isVisible = history
            }
            dragHandle.isVisible = !history
            percent.text = context.getString(R.string.unit_percent, 100)
            measure(View.MeasureSpec.makeMeasureSpec(targetWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            layout(0, 0, measuredWidth, measuredHeight)
            assertTrue(0 < cover.width)
            assertTrue(2 >= abs(3 * cover.width - 2 * cover.height))
            assertEquals(cover.top, bookSummary.top + label.top)
            assertEquals(cover.bottom, bookSummary.top + bookProgress.bottom)
            assertTrue(cover.bottom <= divider.top)
            assertTrue(0 < meter.width)
            assertTrue(0 < format.width && format.right <= bookSummary.width)
            for (field in listOf(label, author)) {
              assertEquals(1, field.lineCount)
              assertTrue(0 < requireNotNull(field.layout).getEllipsisCount(0))
            }
          }
        }
      }
    }
  }

  @Test
  fun onlyTheCoverIsSharedBetweenTheListAndDetails() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val context = ContextThemeWrapper(instrumentation.targetContext, R.style.Theme_Reader)
      val row = BookRowView(context)
      val detail = BookDetailRowView(context)
      val source = RowAdapter.Holder(row)
      val target = RowAdapter.Holder(detail)
      val metadata = listOf(row.label, row.author, row.format, detail.title, detail.author, detail.format)
      val scope = MainScope()
      try {
        val shelf = BookListAdapter(scope)
        val details = BookDetailAdapter(scope)
        for ((id, encoding) in listOf("a" to "UTF-8", "b" to "EPUB")) {
          val book = Book(id.repeat(64), "file", "Title", "Author", encoding, 1)
          for (eink in listOf(false, true)) {
            val palette = Options().change(PreferenceKeys.E_INK, eink).palette(context)
            shelf.render(listOf(Row("book:" + book.id, book.title, book = book)), palette)
            details.render(listOf(Row("#book", book.title, book = book)), palette)
            shelf.onBindViewHolder(source, 0)
            details.onBindViewHolder(target, 0)
            val expected = if (eink) { null } else { BookCover.nameFor(book.id) }
            assertEquals(expected, row.cover.transitionName)
            assertEquals(expected, detail.cover.transitionName)
            assertTrue(metadata.all { null == it.transitionName })
            shelf.onViewRecycled(source)
            details.onViewRecycled(target)
            assertNull(row.cover.transitionName)
            assertNull(detail.cover.transitionName)
          }
        }
      } finally {
        scope.cancel()
      }
    }
  }
}
