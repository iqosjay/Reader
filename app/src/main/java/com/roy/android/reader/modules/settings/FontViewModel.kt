package com.roy.android.reader.modules.settings

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.map

class FontViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = repo.options.map { options ->
    val context = repo.strings
    val imported = repo.font.isFile
    val active = imported && options.text("font").isNotBlank()
    buildList {
      add(Row("system", context.getString(R.string.system_font), selected = !active))
      if (imported) {
        add(Row("imported", context.getString(R.string.imported_font), selected = active))
      }
      add(Row("import", context.getString(R.string.local_import), icon = context.getString(R.string.icon_upload)))
    }
  }
}
