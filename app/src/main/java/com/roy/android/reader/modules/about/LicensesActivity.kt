package com.roy.android.reader.modules.about

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class LicensesActivity : RowsActivity<LicensesViewModel>() {
  override val modelClass = LicensesViewModel::class.java
  override val heading = R.string.licenses

  override suspend fun perform(row: Row, long: Boolean) {
    val file = row.key.substringAfter(':')
    val detail = Bundle().apply { this.putString(LicenseDetailActivity.EXTRA_FILE, file) }
    push(LicenseDetailActivity::class.java, detail)
  }
}
