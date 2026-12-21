package com.roy.android.reader.modules.groups

import com.roy.android.reader.R
import com.roy.android.reader.modules.library.GroupBooksActivity
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class GroupsActivity : RowsActivity<GroupsPresenter>() {
  override fun createPresenter() = GroupsPresenter()
  override val heading = R.string.groups
  override val emptyState = EmptyState(R.string.empty_groups)

  override suspend fun perform(row: Row, long: Boolean) {
    presentActivity(GroupBooksActivity(row.key.removePrefix(GROUP_ROW_PREFIX)))
  }
}
