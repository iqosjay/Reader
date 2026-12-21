package com.roy.android.reader.modules.library

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.parser.NovelFormat
import com.roy.android.reader.theme.Palette
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

interface IBookListView : ListContract.IView {
  fun showSelection(count: Int)
}

abstract class BookListPresenter : BookPresenter() {
  private val selection = MutableStateFlow<Set<String>>(emptySet())
  val selectedIds get() = selection.value
  protected open val history = false
  protected open val supportsDrag = false
  open val archived = false

  override fun onAttach(iv: ListContract.IView) {
    super.onAttach(iv)
    observe {
      selection.collect { ids -> (this@BookListPresenter.iv as? IBookListView)?.showSelection(ids.size) }
    }
  }

  fun setSelection(ids: Set<String>) {
    selection.value = ids
  }

  fun toggle(id: String) {
    val current = selection.value
    selection.value = if (id in current) { current - id } else { current + id }
  }

  protected open fun accepts(book: Book, args: Bundle) = book.archived == archived

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.db.library(), repo.options, query, selection) { books, options, term, ids ->
      val context = repo.strings
      val needle = term.trim()
      val matching = books.filter { book ->
        accepts(book, args) && (book.title.contains(needle, true) || book.author.contains(needle, true))
      }
      val sorted = when (if (history) { 0 } else { options.setting(PreferenceKeys.SORT) }) {
        1           -> matching.sortedByDescending { it.added }
        2           -> matching.sortedBy { it.title }
        3           -> matching.sortedBy { it.author }
        4           -> matching.sortedByDescending { it.progress }
        MANUAL_SORT -> if (supportsDrag) { options.orderShelf(matching) } else { matching }
        else        -> matching
      }
      buildList {
        if (ids.isNotEmpty()) {
          add(Row(ShelfRowKeys.BATCH, context.getString(R.string.manage_selected, ids.size), context.getString(R.string.batch_summary), context.getString(R.string.icon_list)))
          add(Row(ShelfRowKeys.CANCEL, context.getString(R.string.end_selection), icon = context.getString(R.string.icon_cancel)))
        } else if (needle.isBlank()) {
          addAll(header(repo, matching, options))
        }
        val date = if (history) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) } else { null }
        val draggable = supportsDrag && 1 < sorted.size && needle.isEmpty() && ids.isEmpty()
        for (book in sorted) {
          add(Row(ShelfRowKeys.BOOK_PREFIX + book.id, book.title, date?.format(Date(book.updated)).orEmpty(),
            book = book, color = book.coverColor(context), checked = if (ids.isEmpty()) { null } else { book.id in ids }, draggable = draggable))
        }
      }
    }

  protected open fun header(repo: Repository, books: List<Book>, options: Options): List<Row> = emptyList()
}

fun Book.displayAuthor(context: Context) = author.ifBlank { context.getString(R.string.unknown_author) }

fun Book.formatName(context: Context) = context.getString(if (NovelFormat.EPUB == encoding) { R.string.format_epub } else { R.string.format_txt })

fun Book.coverColor(context: Context): Int {
  val family = (id.take(2).toIntOrNull(16) ?: 0) % Palette.families.size
  return Palette.colors(context, family).getValue(Palette.SHADE_700)
}
