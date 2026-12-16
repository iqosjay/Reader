package com.roy.android.reader.modules.detail

import android.os.Bundle
import android.text.format.Formatter
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.modules.library.formatName
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class BookDetailViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) =
    repo.db.library().map { books -> books.find { it.id == args.getString("book") } }
      .distinctUntilChanged().map { book -> if (null == book) emptyList() else details(repo, book) }

  private fun details(repo: Repository, book: Book) = buildList {
    val context = repo.strings
    val fileSize = Formatter.formatShortFileSize(context, File(repo.directory(book.id), "source").length())
    val format = book.formatName(context)
    val summary = if ("EPUB" == book.encoding) {
      context.getString(R.string.book_byline, format, fileSize)
    } else {
      context.getString(R.string.file_info, format, fileSize, book.encoding)
    }
    add(Row("#book", book.title, summary, book = book, color = book.coverColor(context)))
    add(Row("read", context.getString(if (0L < book.updated) R.string.resume_reading else R.string.start_reading), icon = context.getString(R.string.icon_read)))
    add(Row("toc", context.getString(R.string.contents), icon = context.getString(R.string.icon_list)))
    add(Row("search", context.getString(R.string.full_search), icon = context.getString(R.string.icon_search)))
    add(Row("notes", context.getString(R.string.marks), icon = context.getString(R.string.icon_notes)))
    add(Row("rename", context.getString(R.string.edit_book), icon = context.getString(R.string.icon_edit)))
    add(Row("cover", context.getString(R.string.change_cover), icon = context.getString(R.string.icon_image)))
    add(Row("category", context.getString(R.string.change_group), book.category.ifBlank { context.getString(R.string.ungrouped) }, context.getString(R.string.icon_folder)))
    if ("EPUB" != book.encoding) {
      add(Row("reindex", context.getString(R.string.reindex), book.encoding, context.getString(R.string.icon_reindex)))
    }
    add(Row("remove", if (book.archived) context.getString(R.string.unarchive) else context.getString(R.string.archive), icon = context.getString(R.string.icon_archive)))
    add(Row("delete", context.getString(R.string.delete_copy), icon = context.getString(R.string.icon_delete)))
  }
}
