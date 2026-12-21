package com.roy.android.reader.modules.settings

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.backup.backup
import com.roy.android.reader.modules.backup.restore
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.theme.appearanceMode
import com.roy.android.reader.modules.theme.withDefaultTheme
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

class SettingsPresenter : ListPresenter() {
  private companion object {
    const val FOLLOW_SYSTEM = ""
    const val SIMPLIFIED_CHINESE = "zh-Hans"
    const val TRADITIONAL_CHINESE = "zh-Hant"
    const val TRADITIONAL_SCRIPT = "Hant"
    val traditionalRegions = setOf("TW", "HK", "MO")
    val tags = listOf(FOLLOW_SYSTEM, SIMPLIFIED_CHINESE, TRADITIONAL_CHINESE, Locale.ENGLISH.language, Locale.JAPANESE.language)
  }

  private val language = MutableStateFlow(0)
  val languageIndex get() = language.value
  val languageNames get() = languageNames(repo.strings)
  val backupName get() = repo.strings.getString(R.string.backup_filename, System.currentTimeMillis())

  fun backup(uri: Uri) = repo.backup(uri)

  fun restore(uri: Uri) = repo.restore(uri)

  fun resetTheme() {
    val current = repo.options.value
    val defaults = current.withDefaultTheme()
    if (current != defaults) {
      repo.configure(defaults)
    }
  }

  fun syncLanguage(locale: Locale?) {
    val tag = when {
      null == locale                             -> FOLLOW_SYSTEM
      Locale.CHINESE.language == locale.language -> {
        if (TRADITIONAL_SCRIPT == locale.script || locale.country in traditionalRegions) {
          TRADITIONAL_CHINESE
        } else {
          SIMPLIFIED_CHINESE
        }
      }
      else                                       -> locale.language
    }
    language.value = tags.indexOf(tag).coerceAtLeast(0)
  }

  fun selectLanguage(index: Int): String? {
    if (index !in tags.indices || index == language.value) {
      return null
    }
    language.value = index
    return tags[index]
  }

  private fun languageNames(context: Context) = listOf(context.getString(R.string.follow_system)) + context.resources.getStringArray(R.array.languages)

  override fun rows(repo: Repository, args: Bundle) = combine(repo.options, language) { options, index ->
    val context = repo.strings
    val mode = context.getString(options.appearanceMode.label)
    val eink = options.rows(context, PreferenceKeys.E_INK).single()
    listOf(
      Row(SettingsRowKeys.GENERAL_HEADER, context.getString(R.string.settings_general)),
      Row(
        SettingsRowKeys.APPEARANCE, context.getString(R.string.theme), context.getString(R.string.theme_summary, mode),
        context.getString(R.string.icon_theme)
      ),
      Row(SettingsRowKeys.RESET_THEME, context.getString(R.string.theme_default), icon = context.getString(R.string.icon_reset_theme)),
      Row(SettingsRowKeys.LANGUAGE, context.getString(R.string.language), languageNames(context)[index], context.getString(R.string.icon_language)),
      Row(SettingsRowKeys.READING_HEADER, context.getString(R.string.settings_reading)),
      Row(
        SettingsRowKeys.READING, context.getString(R.string.reading_settings), context.getString(R.string.reading_summary),
        context.getString(R.string.icon_type)
      ),
      eink.copy(icon = context.getString(R.string.icon_eink)),
      Row(SettingsRowKeys.DATA_HEADER, context.getString(R.string.data)),
      Row(SettingsRowKeys.IMPORT, context.getString(R.string.import_books), icon = context.getString(R.string.icon_upload)),
      Row(SettingsRowKeys.ARCHIVE, context.getString(R.string.archived), icon = context.getString(R.string.icon_archive)),
      Row(SettingsRowKeys.BACKUP, context.getString(R.string.backup), context.getString(R.string.backup_summary), context.getString(R.string.icon_folder)),
      Row(SettingsRowKeys.RESTORE, context.getString(R.string.restore), context.getString(R.string.restore_summary), context.getString(R.string.icon_history))
    )
  }
}
