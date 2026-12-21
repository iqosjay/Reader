package com.roy.android.reader.modules.library

import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys

private const val ORDER_SEPARATOR = ","

internal const val MANUAL_SORT = 5

internal fun Options.withShelfOrder(ids: List<String>): Options =
  change(PreferenceKeys.SORT, MANUAL_SORT).change(PreferenceKeys.SHELF_ORDER, ids.joinToString(ORDER_SEPARATOR))

internal fun Options.orderShelf(books: List<Book>): List<Book> {
  val remaining = books.associateByTo(HashMap<String, Book>(books.size)) { it.id }
  return buildList(books.size) {
    // A restored order can contain repeated IDs or point to books no longer on the shelf.
    for (id in text(PreferenceKeys.SHELF_ORDER).splitToSequence(ORDER_SEPARATOR)) {
      remaining.remove(id)?.let { add(it) }
    }
    addAll(remaining.values.sortedWith(compareByDescending<Book> { it.added }.thenBy { it.id }))
  }
}
