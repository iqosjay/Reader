package com.roy.android.reader.modules.detail

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.databinding.RowBookDetailBinding
import java.util.Locale
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookDetailLayoutTest {
  @Test
  fun coverKeepsShelfProportionsWhenTheSummaryGrows() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      for (locale in listOf(Locale.SIMPLIFIED_CHINESE, Locale.TRADITIONAL_CHINESE, Locale.ENGLISH, Locale.JAPANESE)) {
        for (scale in listOf(1f, 2f)) {
          val base = instrumentation.targetContext
          val config = Configuration(base.resources.configuration).apply {
            this.fontScale = scale
            setLocale(locale)
          }
          val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_Reader)
          val density = context.resources.displayMetrics.density
          RowBookDetailBinding.inflate(LayoutInflater.from(context)).run {
            title.text = context.getString(R.string.app_name).repeat(24)
            author.text = context.getString(R.string.unknown_author).repeat(24)
            format.setText(R.string.format_txt)
            file.text = context.getString(R.string.book_byline, "4.5 MB", "UTF-8")
            count.text = context.getString(R.string.chapter_count, 635)
            progress.text = context.getString(R.string.progress_read, 100)
            root.run {
              measure(View.MeasureSpec.makeMeasureSpec((320 * density).roundToInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
              layout(0, 0, measuredWidth, measuredHeight)
            }
            assertEquals((104 * density).roundToInt(), cover.width)
            assertEquals((156 * density).roundToInt(), cover.height)
            assertEquals(cover.top, bookSummary.top + title.top)
            assertEquals(bookSummary.height, progress.bottom)
            if (1f == scale) {
              assertEquals(cover.bottom, bookSummary.bottom)
            } else {
              assertTrue(cover.bottom < bookSummary.bottom)
            }
            for (label in listOf(title, author)) {
              assertEquals(1, label.lineCount)
              assertTrue(0 < requireNotNull(label.layout).getEllipsisCount(0))
            }
            val rows = listOf(title, author, fileRow, count, meter, progress)
            assertTrue(rows.zipWithNext().all { (upper, lower) -> upper.bottom <= lower.top })
          }
        }
      }
    }
  }
}
