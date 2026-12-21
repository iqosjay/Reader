package com.roy.android.reader.modules.history

import com.roy.android.reader.R
import com.roy.android.reader.modules.library.CollectionActivity

class HistoryActivity : CollectionActivity<HistoryViewModel>() {
  override val modelClass = HistoryViewModel::class.java
  override val heading = R.string.history
  override val emptyState = EmptyState(R.string.empty_history)
}
