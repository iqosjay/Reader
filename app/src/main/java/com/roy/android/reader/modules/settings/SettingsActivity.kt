package com.roy.android.reader.modules.settings

import android.content.Intent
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
import com.roy.android.reader.repo
import com.roy.android.reader.util.chooseSingle
import com.roy.android.reader.util.confirm

class SettingsActivity : RowsActivity<SettingsViewModel>() {
  override val model = SettingsViewModel::class.java
  override val heading = R.string.settings

  private val backup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
    uri?.let { repo.backup(it) }
  }
  private val restore = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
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
      "appearance" -> startActivity(Intent(this, ThemeActivity::class.java))
      "language"   -> {
        val index = chooseSingle(row.title, viewModel.languageNames(this), viewModel.language.value)
        if (index in viewModel.tags.indices && index != viewModel.language.value) {
          viewModel.language.value = index
          AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(viewModel.tags[index]))
        }
      }
      "reading"    -> startActivity(Intent(this, ReadingSettingsActivity::class.java))
      "import"     -> startActivity(Intent(this, ImportActivity::class.java))
      "archive"    -> startActivity(Intent(this, ArchiveActivity::class.java))
      "save"       -> backup.launch(getString(R.string.backup_filename, System.currentTimeMillis()))
      "restore"    -> if (confirm(getString(R.string.restore_title), getString(R.string.restore_confirm))) {
        restore.launch(arrayOf("*/*"))
      }
      "licenses"   -> startActivity(Intent(this, LicensesActivity::class.java))
      else         -> chooseSetting(row.key)
    }
  }
}
