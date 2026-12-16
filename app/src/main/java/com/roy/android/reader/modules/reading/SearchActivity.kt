package com.roy.android.reader.modules.reading

import com.roy.android.reader.R

class SearchActivity : LocationsActivity<SearchViewModel>() {
  override val model = SearchViewModel::class.java
  override val heading = R.string.full_search
  override val searchHint = R.string.find_text
  override val initiallySearching = true
}
