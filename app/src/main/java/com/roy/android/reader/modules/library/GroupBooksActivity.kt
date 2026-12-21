package com.roy.android.reader.modules.library

import com.roy.android.reader.R

class GroupBooksActivity : CollectionActivity<GroupBooksViewModel>() {
  override val modelClass = GroupBooksViewModel::class.java
  override val heading = R.string.ungrouped
  override val emptyState = EmptyState(R.string.empty_group_books)
  override val pageTitle get() = args.getString("group").orEmpty().ifBlank { super.pageTitle }
}
