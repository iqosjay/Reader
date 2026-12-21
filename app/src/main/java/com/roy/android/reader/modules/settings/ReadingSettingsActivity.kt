package com.roy.android.reader.modules.settings

import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input

class ReadingSettingsActivity : RowsActivity<ReadingSettingsPresenter>() {
  override fun createPresenter() = ReadingSettingsPresenter()
  override fun createAdapter() = SettingsAdapter(viewLifecycleOwner.lifecycleScope, ::select, withIcons = false)
  override val heading = R.string.reading_settings
  private val texture by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let(presenter::importTexture)
  }

  override suspend fun perform(row: Row, long: Boolean) {
    val key = row.key
    when (key) {
      PreferenceKeys.RULES         -> host.input(getString(R.string.rules), presenter.rules, 8)?.let(presenter::saveRules)
      PreferenceKeys.FONT          -> presentActivity(FontActivity())
      PreferenceKeys.TEXTURE       -> {
        when (host.choose(viewLifecycleOwner, row.title, listOf(getString(R.string.local_import), getString(R.string.reset)))) {
          0 -> texture.launch(arrayOf(MimeTypes.IMAGE))
          1 -> presenter.resetTexture()
        }
      }
      SettingsRowKeys.PAPER_COLORS -> {
        val background = host.input(getString(R.string.input_paper), presenter.paper) ?: return
        val foreground = host.input(getString(R.string.input_ink), presenter.ink) ?: return
        presenter.setPaperColors(background, foreground)
      }
      else                         -> host.chooseSetting(key, viewLifecycleOwner)
    }
  }
}
