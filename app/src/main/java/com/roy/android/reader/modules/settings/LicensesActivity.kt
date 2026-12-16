package com.roy.android.reader.modules.settings

import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.util.info
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LicensesActivity : RowsActivity<LicensesViewModel>() {
  override val model = LicensesViewModel::class.java
  override val heading = R.string.licenses

  override suspend fun perform(row: Row, long: Boolean) {
    val file = row.key.substringAfter(':')
    val body = withContext(Dispatchers.IO) {
      assets.open("licenses/$file").bufferedReader().use { it.readText() }
    }
    info(row.title, body)
  }
}
