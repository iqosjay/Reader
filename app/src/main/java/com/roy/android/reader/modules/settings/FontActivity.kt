package com.roy.android.reader.modules.settings

import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class FontActivity : RowsActivity<FontViewModel>() {
  override val modelClass = FontViewModel::class.java
  override val verticalTransition = true
  override val heading = R.string.reader_font
  private val picker by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, "font") }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      "import"             -> picker.launch(arrayOf("*/*"))
      "system", "imported" -> {
        if (!row.selected) {
          // Keep the imported file available when switching back to the default.
          repo.configure("font", if ("system" == row.key) "" else System.currentTimeMillis().toString())
        }
        finish()
      }
    }
  }
}
