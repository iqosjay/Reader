package com.roy.android.reader.modules.reading

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.library.bookArgs

abstract class LocationsActivity<P : ListPresenter>(args: Bundle) : RowsActivity<P>(args) {
  override suspend fun perform(row: Row, long: Boolean) {
    if (row.key.startsWith(LocationRowKeys.JUMP_PREFIX)) {
      val parts = row.key.removePrefix(LocationRowKeys.JUMP_PREFIX).split(':')
      openPosition(args.getString(PageArgs.BOOK).orEmpty(), parts[0].toInt(), parts[1].toInt())
    }
  }
}

class ContentsActivity(bookId: String, chapter: Int) : LocationsActivity<ContentsPresenter>(bookArgs(bookId, chapter)) {
  override fun createPresenter() = ContentsPresenter()
  override val heading = R.string.contents
  override val emptyState = EmptyState(R.string.catalog_empty_chapters)
  override val searchHint = R.string.find_chapter
  override fun firstItem(rows: List<Row>) = rows.indexOfFirst { it.selected }
}
