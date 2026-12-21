package com.roy.android.reader.modules.library

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs

class GroupBooksActivity(group: String) : CollectionActivity<GroupBooksPresenter>(
  Bundle().apply { this.putString(PageArgs.GROUP, group) }
) {
  override fun createPresenter() = GroupBooksPresenter()
  override val heading = R.string.ungrouped
  override val emptyState = EmptyState(R.string.empty_group_books)
  override val pageTitle get() = args.getString(PageArgs.GROUP).orEmpty().ifBlank { super.pageTitle }
}
