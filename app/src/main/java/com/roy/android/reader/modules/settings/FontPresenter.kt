package com.roy.android.reader.modules.settings

import android.net.Uri
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.map

class FontPresenter : ListPresenter() {
  fun importFont(uri: Uri) = repo.asset(uri, PreferenceKeys.FONT)

  fun selectFont(row: Row) {
    if (!row.selected) {
      // Keep the imported file available when switching back to the default.
      repo.configure(PreferenceKeys.FONT, if (SettingsRowKeys.SYSTEM_FONT == row.key) { "" } else { System.currentTimeMillis().toString() })
    }
  }

  override fun rows(repo: Repository, args: Bundle) = repo.options.map { options ->
    val context = repo.strings
    val imported = repo.font.isFile
    val active = imported && options.text(PreferenceKeys.FONT).isNotBlank()
    buildList {
      add(Row(SettingsRowKeys.SYSTEM_FONT, context.getString(R.string.system_font), selected = !active))
      if (imported) {
        add(Row(SettingsRowKeys.IMPORTED_FONT, context.getString(R.string.imported_font), selected = active))
      }
      add(Row(SettingsRowKeys.IMPORT, context.getString(R.string.local_import), icon = context.getString(R.string.icon_upload)))
    }
  }
}
