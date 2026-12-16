package com.roy.android.reader.modules.importing

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.map

class ImportViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = repo.options.map { options ->
    val context = repo.strings
    listOf(
      Row("files", context.getString(R.string.files), context.getString(R.string.multiple_files), context.getString(R.string.icon_file)),
      Row("folder", context.getString(R.string.scan_folder), context.getString(R.string.scan_nested), context.getString(R.string.icon_folder)),
      Row("wifi", context.getString(R.string.wifi_title), context.getString(R.string.wifi_brief), context.getString(R.string.icon_wifi)),
      Row("#encoding", context.getString(R.string.txt_options)),
      Row("encoding", context.getString(R.string.encoding), options.text("encoding").ifEmpty { context.getString(R.string.auto_detect) }),
      Row("pattern", context.getString(R.string.chapter_pattern), options.text("pattern").ifEmpty { context.getString(R.string.auto_detect) }),
      Row("#copy", context.getString(R.string.independent_copy))
    )
  }
}
