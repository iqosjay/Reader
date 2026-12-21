package com.roy.android.reader.modules.reading

import com.roy.android.reader.R
import com.roy.android.reader.common.R as CommonR

class SearchActivity : LocationsActivity<SearchViewModel>() {
  override val modelClass = SearchViewModel::class.java
  override val heading = R.string.full_search
  override val emptyState = EmptyState(R.string.search_hint, CommonR.drawable.ic_bar_search)
  override val searchHint = R.string.find_text
  override val initiallySearching = true
}
