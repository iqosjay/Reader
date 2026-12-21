package com.roy.android.reader.modules.settings

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.roy.android.reader.R
import com.roy.android.reader.modules.backup.backup
import com.roy.android.reader.modules.backup.restore
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm

class SettingsActivity : RowsActivity<SettingsViewModel>() {
  override val modelClass = SettingsViewModel::class.java
  override val heading = R.string.settings

  private val backup by activityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
    uri?.let { repo.backup(it) }
  }
  private val restore by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.restore(it) }
  }

  override fun onResume() {
    super.onResume()
    val locales = AppCompatDelegate.getApplicationLocales()
    val primary = if (locales.isEmpty) null else locales[0]
    val tag = primary?.let { locale ->
      when (locale.language) {
        "zh" -> if ("Hant" == locale.script || locale.country in listOf("TW", "HK", "MO")) "zh-Hant" else "zh-Hans"
        else -> locale.language
      }
    }.orEmpty()
    viewModel.language.value = viewModel.tags.indexOf(tag).coerceAtLeast(0)
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      "appearance" -> push(ThemeActivity::class.java)
      "language"   -> {
        val index = host.choose(viewLifecycleOwner, row.title, viewModel.languageNames(context), viewModel.language.value)
        if (index in viewModel.tags.indices && index != viewModel.language.value) {
          viewModel.language.value = index
          AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(viewModel.tags[index]))
        }
      }
      "reading"    -> push(ReadingSettingsActivity::class.java)
      "import"     -> push(ImportActivity::class.java)
      "archive"    -> push(ArchiveActivity::class.java)
      "save"       -> backup.launch(getString(R.string.backup_filename, System.currentTimeMillis()))
      "restore"    -> if (host.confirm(getString(R.string.restore_title), getString(R.string.restore_confirm))) {
        restore.launch(arrayOf("*/*"))
      }
      else         -> host.chooseSetting(row.key, viewLifecycleOwner)
    }
  }
}
