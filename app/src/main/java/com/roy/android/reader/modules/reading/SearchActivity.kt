package com.roy.android.reader.modules.reading

import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.modules.library.bookArgs

class SearchActivity(bookId: String) : LocationsActivity<SearchPresenter>(bookArgs(bookId)) {
  var readerChapter: Int?
    get() = args.getInt(PageArgs.CHAPTER).takeIf { args.getBoolean(PageArgs.FROM_READER) }
    set(value) {
      args.let {
        if (null == value) {
          it.remove(PageArgs.FROM_READER)
          it.remove(PageArgs.CHAPTER)
        } else {
          it.putBoolean(PageArgs.FROM_READER, true)
          it.putInt(PageArgs.CHAPTER, value)
        }
      }
    }

  override fun createPresenter() = SearchPresenter()
  override val heading = R.string.full_search
  override val emptyState = EmptyState(R.string.search_hint, CommonR.drawable.ic_bar_search)
  override val searchHint = R.string.find_text
  override val initiallySearching = true
}
