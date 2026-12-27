package com.roy.android.reader

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.about.LicenseDetailActivity
import com.roy.android.reader.modules.about.LicensesActivity
import com.roy.android.reader.modules.detail.BookDetailActivity
import com.roy.android.reader.modules.groups.GroupsActivity
import com.roy.android.reader.modules.history.HistoryActivity
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.library.GroupBooksActivity
import com.roy.android.reader.modules.main.MainActivity
import com.roy.android.reader.modules.main.ReaderRoutes
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ContentsActivity
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.reading.SearchActivity
import com.roy.android.reader.modules.scanner.ScannerActivity
import com.roy.android.reader.modules.settings.FontActivity
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.modules.transfer.SendBookActivity
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.parser.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderRoutesTest {
  @Test
  fun everyPageCanBeReconstructedFromItsKeyAndArguments() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val pages = listOf(
        MainActivity(), AboutActivity(), LicensesActivity(), LicenseDetailActivity("example.txt"),
        BookDetailActivity("book"), GroupsActivity(), HistoryActivity(), ImportActivity(),
        ArchiveActivity(), GroupBooksActivity("group"), NotesActivity("book"),
        ContentsActivity("book", 7), ReadingActivity("book").apply {
          this.initialPosition = Position(7, 19)
          this.returnToCover = true
          this.frameKey = "transient-frame"
        },
        SearchActivity("book").apply { this.readerChapter = 7 }, ScannerActivity(), FontActivity(), ReadingSettingsActivity(),
        SettingsActivity(), StatisticsActivity(), ThemeActivity(), TransferActivity(), SendBookActivity()
      )
      val direct = ScannerActivity(direct = true)
      val restoredScanner = ReaderRoutes.restore(ReaderRoutes.key(direct), Bundle(direct.args))
      assertTrue(restoredScanner.args.getBoolean(ScannerActivity.EXTRA_DIRECT))
      assertEquals(pages.size, pages.map(ReaderRoutes::key).distinct().size)
      for (original in pages) {
        val key = ReaderRoutes.key(original)
        val args = Bundle(original.args)
        assertTrue(key, ReaderRoutes.supports(key, args))
        val restored = ReaderRoutes.restore(key, args)
        assertNotSame(original, restored)
        if (restored is ReadingActivity) {
          assertEquals(Position(7, 19), restored.initialPosition)
          assertTrue(restored.returnToCover)
          assertTrue(null == restored.frameKey)
        }
        if (restored is SearchActivity) {
          assertEquals(7, restored.readerChapter)
        }
        assertEquals(original::class, restored::class)
        assertEquals(args.keySet(), restored.args.keySet())
        for (name in args.keySet()) {
          when (name) {
            PageArgs.CHAPTER, PageArgs.OFFSET                       -> assertEquals(args.getInt(name), restored.args.getInt(name))
            PageArgs.FROM_READER, BookOpening.EXTRA_RETURN_TO_COVER -> assertEquals(args.getBoolean(name), restored.args.getBoolean(name))
            else                                                    -> assertEquals(args.getString(name), restored.args.getString(name))
          }
        }
      }
    }
  }

  @Test
  fun savedReadingPageStillUsesTheOriginalKeys() {
    // Keep this fixture independent of production constants to catch incompatible changes.
    val saved = Bundle().apply {
      this.putString("book", "example")
      this.putInt("chapter", 5)
      this.putInt("offset", 7)
      this.putBoolean("return_to_cover", true)
    }
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      assertTrue(ReaderRoutes.supports("reading", saved))
      val restored = ReaderRoutes.restore("reading", saved)
      assertTrue(restored is ReadingActivity)
      assertEquals("example", restored.args.getString(PageArgs.BOOK))
      assertEquals(5, restored.args.getInt(PageArgs.CHAPTER))
      assertEquals(7, restored.args.getInt(PageArgs.OFFSET))
      assertTrue(restored.args.getBoolean(BookOpening.EXTRA_RETURN_TO_COVER))
    }
  }

  @Test
  fun unknownOrIncompletePagesAreRejected() {
    assertFalse(ReaderRoutes.supports("unknown", Bundle.EMPTY))
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val required = listOf(ReadingActivity("book"), LicenseDetailActivity("example.txt"), GroupBooksActivity("group"))
      for (activity in required) {
        val key = ReaderRoutes.key(activity)
        assertFalse(key, ReaderRoutes.supports(key, Bundle.EMPTY))
      }
    }
  }
}
