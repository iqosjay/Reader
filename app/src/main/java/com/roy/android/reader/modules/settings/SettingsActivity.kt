package com.roy.android.reader.modules.settings

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm

class SettingsActivity : RowsActivity<SettingsPresenter>() {
  override fun createPresenter() = SettingsPresenter()
  override fun createAdapter() = SettingsAdapter(viewLifecycleOwner.lifecycleScope, ::select, withIcons = true)
  override val heading = R.string.settings

  private val backup by activityResult(ActivityResultContracts.CreateDocument(MimeTypes.ZIP)) { uri ->
    uri?.let(presenter::backup)
  }
  private val restore by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let(presenter::restore)
  }

  override fun onResume() {
    super.onResume()
    val locales = AppCompatDelegate.getApplicationLocales()
    presenter.syncLanguage(if (locales.isEmpty) { null } else { locales[0] })
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      SettingsRowKeys.APPEARANCE  -> presentActivity(ThemeActivity())
      SettingsRowKeys.RESET_THEME -> presenter.resetTheme()
      SettingsRowKeys.LANGUAGE    -> {
        val index = host.choose(viewLifecycleOwner, row.title, presenter.languageNames, presenter.languageIndex)
        presenter.selectLanguage(index)?.let { tag ->
          AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
      }
      SettingsRowKeys.READING     -> presentActivity(ReadingSettingsActivity())
      SettingsRowKeys.IMPORT      -> presentActivity(ImportActivity())
      SettingsRowKeys.ARCHIVE     -> presentActivity(ArchiveActivity())
      SettingsRowKeys.BACKUP      -> backup.launch(presenter.backupName)
      SettingsRowKeys.RESTORE     -> if (host.confirm(getString(R.string.restore_title), getString(R.string.restore_confirm))) {
        restore.launch(arrayOf(MimeTypes.ANY))
      }
      else                        -> host.chooseSetting(row.key, viewLifecycleOwner)
    }
  }
}
