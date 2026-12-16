package com.roy.android.reader.modules.groups

import android.content.Intent
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.GroupBooksActivity
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class GroupsActivity : RowsActivity<GroupsViewModel>() {
  override val model = GroupsViewModel::class.java
  override val heading = R.string.groups
  override val emptyState = EmptyState(R.string.empty_groups)

  override suspend fun perform(row: Row, long: Boolean) {
    startActivity(Intent(this, GroupBooksActivity::class.java).putExtra("group", row.key.substringAfter(':')))
  }
}
