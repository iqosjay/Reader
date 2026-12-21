package com.roy.android.reader.modules.settings

import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.R
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class FontActivity : RowsActivity<FontPresenter>() {
  override fun createPresenter() = FontPresenter()
  override val verticalTransition = true
  override val heading = R.string.reader_font
  private val picker by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let(presenter::importFont)
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      SettingsRowKeys.IMPORT                                     -> picker.launch(arrayOf(MimeTypes.ANY))
      SettingsRowKeys.SYSTEM_FONT, SettingsRowKeys.IMPORTED_FONT -> {
        presenter.selectFont(row)
        finish()
      }
    }
  }
}
