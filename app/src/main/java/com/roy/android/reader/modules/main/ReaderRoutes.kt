package com.roy.android.reader.modules.main

import android.os.Bundle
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
import com.roy.android.reader.modules.theme.ThemeEditorActivity
import com.roy.android.reader.modules.transfer.SendBookActivity
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.parser.Position
import lib.roy.android.ktv.base.VirtualActivity
import lib.roy.android.ktv.navigation.ActivityRoutes

/** Navigation uses the supplied instance. Only host recreation runs these constructors again. */
internal object ReaderRoutes : ActivityRoutes {
  private const val ABOUT = "about"
  private const val LICENSE_DETAIL = "license_detail"
  private const val LICENSES = "licenses"
  private const val BOOK_DETAIL = "book_detail"
  private const val GROUPS = "groups"
  private const val HISTORY = "history"
  private const val IMPORT = "import"
  private const val ARCHIVE = "archive"
  private const val GROUP_BOOKS = "group_books"
  private const val MAIN = "main"
  private const val NOTES = "notes"
  private const val CONTENTS = "contents"
  private const val READING = "reading"
  private const val SEARCH = "search"
  private const val SCANNER = "scanner"
  private const val FONT = "font"
  private const val READING_SETTINGS = "reading_settings"
  private const val SETTINGS = "settings"
  private const val STATISTICS = "statistics"
  private const val THEME = "theme"
  private const val THEME_EDITOR = "theme_editor"
  private const val SEND_BOOK = "send_book"
  private const val TRANSFER = "transfer"

  private const val ERROR_UNREGISTERED_PAGE = "Unregistered page"
  private const val ERROR_INVALID_PAGE_KEY = "Invalid page key"

  override fun key(activity: VirtualActivity): String = when (activity) {
    is AboutActivity            -> ABOUT
    is LicenseDetailActivity    -> LICENSE_DETAIL
    is LicensesActivity         -> LICENSES
    is BookDetailActivity       -> BOOK_DETAIL
    is GroupsActivity           -> GROUPS
    is HistoryActivity          -> HISTORY
    is ImportActivity           -> IMPORT
    is ArchiveActivity          -> ARCHIVE
    is GroupBooksActivity       -> GROUP_BOOKS
    is MainActivity             -> MAIN
    is NotesActivity            -> NOTES
    is ContentsActivity         -> CONTENTS
    is ReadingActivity          -> READING
    is SearchActivity           -> SEARCH
    is ScannerActivity          -> SCANNER
    is FontActivity             -> FONT
    is ReadingSettingsActivity  -> READING_SETTINGS
    is SettingsActivity         -> SETTINGS
    is StatisticsActivity       -> STATISTICS
    is ThemeActivity            -> THEME
    is ThemeEditorActivity      -> THEME_EDITOR
    is SendBookActivity         -> SEND_BOOK
    is TransferActivity         -> TRANSFER
    else                        -> error(ERROR_UNREGISTERED_PAGE)
  }

  override fun supports(key: String, args: Bundle): Boolean = when (key) {
    BOOK_DETAIL, READING, CONTENTS, SEARCH   -> !args.getString(PageArgs.BOOK).isNullOrBlank() &&
      0 <= args.getInt(PageArgs.CHAPTER) && 0 <= args.getInt(PageArgs.OFFSET)
    GROUP_BOOKS                              -> null != args.getString(PageArgs.GROUP)
    LICENSE_DETAIL                           -> !args.getString(LicenseDetailActivity.EXTRA_FILE).isNullOrBlank()
    MAIN, NOTES, ABOUT, LICENSES, GROUPS,
    HISTORY, IMPORT, ARCHIVE, SCANNER, FONT,
    READING_SETTINGS, SETTINGS, STATISTICS,
    THEME, THEME_EDITOR, TRANSFER, SEND_BOOK -> true
    else                                     -> false
  }

  override fun restore(key: String, args: Bundle): VirtualActivity {
    val book = args.getString(PageArgs.BOOK).orEmpty()
    val chapter = args.getInt(PageArgs.CHAPTER)
    return when (key) {
      ABOUT            -> AboutActivity()
      LICENSE_DETAIL   -> LicenseDetailActivity(args.getString(LicenseDetailActivity.EXTRA_FILE).orEmpty())
      LICENSES         -> LicensesActivity()
      BOOK_DETAIL      -> BookDetailActivity(book)
      GROUPS           -> GroupsActivity()
      HISTORY          -> HistoryActivity()
      IMPORT           -> ImportActivity()
      ARCHIVE          -> ArchiveActivity()
      GROUP_BOOKS      -> GroupBooksActivity(args.getString(PageArgs.GROUP).orEmpty())
      MAIN             -> MainActivity()
      NOTES            -> NotesActivity(book)
      CONTENTS         -> ContentsActivity(book, chapter)
      READING          -> ReadingActivity(
        book,
        if (args.containsKey(PageArgs.CHAPTER)) {
          Position(chapter, args.getInt(PageArgs.OFFSET))
        } else {
          null
        },
        args.getBoolean(BookOpening.EXTRA_RETURN_TO_COVER)
      )
      SEARCH           -> SearchActivity(book, args.getBoolean(PageArgs.FROM_READER), chapter)
      SCANNER          -> ScannerActivity(args.getBoolean(ScannerActivity.EXTRA_DIRECT))
      SEND_BOOK        -> SendBookActivity()
      FONT             -> FontActivity()
      READING_SETTINGS -> ReadingSettingsActivity()
      SETTINGS         -> SettingsActivity()
      STATISTICS       -> StatisticsActivity()
      THEME            -> ThemeActivity()
      THEME_EDITOR     -> ThemeEditorActivity(args.getString(ThemeEditorActivity.EXTRA_THEME))
      TRANSFER         -> TransferActivity()
      else             -> error(ERROR_INVALID_PAGE_KEY)
    }
  }
}
