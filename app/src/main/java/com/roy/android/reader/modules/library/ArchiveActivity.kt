package com.roy.android.reader.modules.library

import com.roy.android.reader.R

class ArchiveActivity : CollectionActivity<ArchivePresenter>() {
  override fun createPresenter() = ArchivePresenter()
  override val heading = R.string.archived
  override val emptyState = EmptyState(R.string.empty_archive)
}
