package com.roy.android.reader.modules.settings

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

class SettingsViewModel : ListViewModel() {
  val language = MutableStateFlow(0)
  val tags = listOf("", "zh-Hans", "zh-Hant", "en", "ja")

  fun languageNames(context: Context) = listOf(context.getString(R.string.follow_system)) + context.resources.getStringArray(R.array.languages)

  override fun rows(repo: Repository, args: Bundle) = combine(repo.options, language) { options, index ->
    val context = repo.strings
    listOf(
      Row("appearance", context.getString(R.string.theme), context.getString(R.string.theme_summary), context.getString(R.string.icon_theme)),
      Row("language", context.getString(R.string.language), languageNames(context)[index], context.getString(R.string.icon_language)),
      Row("reading", context.getString(R.string.reading_settings), context.getString(R.string.reading_summary), context.getString(R.string.icon_type))
    ) + options.rows(context, "eink") + listOf(
      Row("#data", context.getString(R.string.data)),
      Row("import", context.getString(R.string.import_books), icon = context.getString(R.string.icon_upload)),
      Row("archive", context.getString(R.string.archived), icon = context.getString(R.string.icon_archive)),
      Row("save", context.getString(R.string.backup), context.getString(R.string.backup_summary), context.getString(R.string.icon_folder)),
      Row("restore", context.getString(R.string.restore), context.getString(R.string.restore_summary), context.getString(R.string.icon_history)),
      Row("licenses", context.getString(R.string.licenses), context.getString(R.string.version_name))
    )
  }
}
