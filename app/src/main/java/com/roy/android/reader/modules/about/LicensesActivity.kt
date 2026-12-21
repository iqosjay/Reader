package com.roy.android.reader.modules.about

import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class LicensesActivity : RowsActivity<LicensesPresenter>() {
  override fun createPresenter() = LicensesPresenter()
  override val heading = R.string.licenses

  override suspend fun perform(row: Row, long: Boolean) {
    val file = row.key.removePrefix(LICENSE_ROW_PREFIX)
    presentActivity(LicenseDetailActivity(file))
  }
}
