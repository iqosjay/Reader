package com.roy.android.reader.modules.reading

import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.modules.library.bookArgs

class SearchActivity(bookId: String, fromReader: Boolean = false, chapter: Int = 0) : LocationsActivity<SearchPresenter>(
  bookArgs(bookId, chapter).apply { this.putBoolean(PageArgs.FROM_READER, fromReader) }
) {
  override fun createPresenter() = SearchPresenter()
  override val heading = R.string.full_search
  override val emptyState = EmptyState(R.string.search_hint, CommonR.drawable.ic_bar_search)
  override val searchHint = R.string.find_text
  override val initiallySearching = true
}
