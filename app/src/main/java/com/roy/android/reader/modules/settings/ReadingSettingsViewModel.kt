package com.roy.android.reader.modules.settings

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import kotlinx.coroutines.flow.map

class ReadingSettingsViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = repo.options.map { it.readingRows(repo.strings) }
}
