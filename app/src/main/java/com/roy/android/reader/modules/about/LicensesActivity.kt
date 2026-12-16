package com.roy.android.reader.modules.about

import android.content.Intent
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class LicensesActivity : RowsActivity<LicensesViewModel>() {
  override val model = LicensesViewModel::class.java
  override val heading = R.string.licenses

  override suspend fun perform(row: Row, long: Boolean) {
    val file = row.key.substringAfter(':')
    startActivity(Intent(this, LicenseDetailActivity::class.java).putExtra(LicenseDetailActivity.EXTRA_FILE, file))
  }
}
