package com.roy.android.reader.modules.reading

import com.roy.android.reader.R
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

abstract class LocationsActivity<VM : ListViewModel> : RowsActivity<VM>() {
  override suspend fun perform(row: Row, long: Boolean) {
    if (row.key.startsWith("jump:")) {
      val parts = row.key.split(':')
      openPosition(bookId, parts[1].toInt(), parts[2].toInt())
    }
  }
}

class ContentsActivity : LocationsActivity<ContentsViewModel>() {
  override val modelClass = ContentsViewModel::class.java
  override val heading = R.string.contents
  override val emptyState = EmptyState(R.string.catalog_empty_chapters)
  override val searchHint = R.string.find_chapter
  override fun firstItem(rows: List<Row>) = rows.indexOfFirst { it.selected }
}
