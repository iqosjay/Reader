package com.roy.android.reader.modules.detail

import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.data.BookFiles
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.library.BookPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.parser.NovelFormat
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal object DetailRowKeys {
  const val HEADER = "#book"
  const val READ = "read"
  const val CONTENTS = "toc"
  const val SEARCH = "search"
  const val NOTES = "notes"
  const val COVER = "cover"
  const val GROUP = "category"
  const val RENAME = "rename"
  const val REINDEX = "reindex"
  const val ARCHIVE = "remove"
  const val DELETE = "delete"
}

class BookDetailPresenter : BookPresenter() {
  fun changeCover(id: String, uri: Uri) = repo.asset(uri, id)

  suspend fun rename(id: String, title: String, author: String) = repo.db.rename(id, title, author)

  fun reindex(book: Book, encoding: String, pattern: String) = repo.reindex(book, encoding, pattern)

  override fun rows(repo: Repository, args: Bundle) =
    repo.db.library().map { books -> books.find { it.id == args.getString(PageArgs.BOOK) } }
      .distinctUntilChanged().map { book -> if (null == book) { emptyList() } else { details(repo, book) } }

  private fun details(repo: Repository, book: Book) = buildList {
    val context = repo.strings
    val fileSize = Formatter.formatShortFileSize(context, File(repo.directory(book.id), BookFiles.SOURCE).length())
    val summary = if (NovelFormat.EPUB == book.encoding) {
      fileSize
    } else {
      context.getString(R.string.book_byline, fileSize, book.encoding)
    }
    val count = repo.splitChapters(book.id)?.starts?.size ?: book.count
    add(Row(DetailRowKeys.HEADER, book.title, summary, book = book.copy(count = count), color = book.coverColor(context)))
    val readLabel = if (0L < book.updated) { R.string.resume_reading } else { R.string.start_reading }
    add(Row(DetailRowKeys.READ, context.getString(readLabel), icon = context.getString(R.string.icon_read)))
    add(Row(DetailRowKeys.CONTENTS, context.getString(R.string.contents), icon = context.getString(R.string.icon_list)))
    add(Row(DetailRowKeys.SEARCH, context.getString(R.string.full_search), icon = context.getString(R.string.icon_search)))
    add(Row(DetailRowKeys.NOTES, context.getString(R.string.marks), icon = context.getString(R.string.icon_notes)))
    add(Row(DetailRowKeys.RENAME, context.getString(R.string.edit_book), icon = context.getString(R.string.icon_edit)))
    add(Row(DetailRowKeys.COVER, context.getString(R.string.change_cover), icon = context.getString(R.string.icon_image)))
    add(Row(DetailRowKeys.GROUP, context.getString(R.string.change_group), book.category.ifBlank { context.getString(R.string.ungrouped) }, context.getString(R.string.icon_folder)))
    if (NovelFormat.EPUB != book.encoding) {
      add(Row(DetailRowKeys.REINDEX, context.getString(R.string.reindex), book.encoding, context.getString(R.string.icon_reindex)))
    }
    val archiveLabel = if (book.archived) { R.string.unarchive } else { R.string.archive }
    add(Row(DetailRowKeys.ARCHIVE, context.getString(archiveLabel), icon = context.getString(R.string.icon_archive)))
    add(Row(DetailRowKeys.DELETE, context.getString(R.string.delete_copy), icon = context.getString(R.string.icon_delete)))
  }
}
