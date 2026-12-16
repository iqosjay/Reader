package com.roy.android.reader.modules.library

import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options

internal const val MANUAL_SORT = 5
private const val SHELF_ORDER = "shelfOrder"

internal fun Options.withShelfOrder(ids: List<String>): Options =
  change("sort", MANUAL_SORT).change(SHELF_ORDER, ids.joinToString(","))

internal fun Options.orderShelf(books: List<Book>): List<Book> {
  val remaining = books.associateByTo(HashMap<String, Book>(books.size)) { it.id }
  return buildList(books.size) {
    // A restored order can contain repeated IDs or point to books no longer on the shelf.
    for (id in text(SHELF_ORDER).splitToSequence(',')) {
      remaining.remove(id)?.let { add(it) }
    }
    addAll(remaining.values.sortedWith(compareByDescending<Book> { it.added }.thenBy { it.id }))
  }
}
