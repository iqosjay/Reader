package com.roy.android.reader.modules.library

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.theme.Palette
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

abstract class BookListViewModel : ListViewModel() {
  val selection = MutableStateFlow<Set<String>>(emptySet())
  protected open val history = false
  open val archived = false

  fun toggle(id: String) {
    val current = selection.value
    selection.value = if (id in current) current - id else current + id
  }

  protected open fun accepts(book: Book, args: Bundle) = book.archived == archived

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.db.library(), repo.options, query, selection) { books, options, term, ids ->
      val context = repo.strings
      val needle = term.trim()
      val matching = books.filter { book ->
        accepts(book, args) && (book.title.contains(needle, true) || book.author.contains(needle, true))
      }
      val sorted = when (if (history) 0 else options.setting("sort")) {
        1    -> matching.sortedByDescending { it.added }
        2    -> matching.sortedBy { it.title }
        3    -> matching.sortedBy { it.author }
        4    -> matching.sortedByDescending { it.progress }
        else -> matching
      }
      buildList {
        if (ids.isNotEmpty()) {
          add(Row("batch", context.getString(R.string.manage_selected, ids.size), context.getString(R.string.batch_summary), context.getString(R.string.icon_list)))
          add(Row("cancel", context.getString(R.string.end_selection), icon = context.getString(R.string.icon_cancel)))
        } else if (needle.isBlank()) {
          addAll(header(repo, matching, options))
        }
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        for (book in sorted) {
          val summary = if (history) date.format(Date(book.updated)) else book.displayAuthor(context)
          add(Row("book:" + book.id, book.title, context.getString(R.string.book_byline, summary, book.formatName(context)),
            book = book, color = book.coverColor(context), checked = if (ids.isEmpty()) null else book.id in ids))
        }
      }
    }

  protected open fun header(repo: Repository, books: List<Book>, options: Options): List<Row> = emptyList()
}

fun Book.displayAuthor(context: Context) = author.ifBlank { context.getString(R.string.unknown_author) }

fun Book.formatName(context: Context) = context.getString(if ("EPUB" == encoding) R.string.format_epub else R.string.format_txt)

fun Book.coverColor(context: Context): Int {
  val family = (id.take(2).toIntOrNull(16) ?: 0) % Palette.families.size
  return Palette.colors(context, family).getValue("700")
}
