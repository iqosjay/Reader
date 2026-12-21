package com.roy.android.reader.modules.groups

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.map

internal const val GROUP_ROW_PREFIX = "group:"

class GroupsPresenter : ListPresenter() {
  override fun rows(repo: Repository, args: Bundle) = repo.db.library().map { books ->
    val context = repo.strings
    books.filterNot { it.archived }.groupBy { it.category }.map { (name, list) ->
      Row(GROUP_ROW_PREFIX + name, name.ifBlank { context.getString(R.string.ungrouped) }, context.getString(R.string.books_count, list.size), context.getString(R.string.icon_folder))
    }
  }
}
