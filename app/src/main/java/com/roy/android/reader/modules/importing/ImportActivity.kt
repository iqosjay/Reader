package com.roy.android.reader.modules.importing

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.settings.encodings
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input

class ImportActivity : RowsActivity<ImportViewModel>() {
  override val model = ImportViewModel::class.java
  override val heading = R.string.import_books
  private val picker = BookPicker(this)

  override suspend fun perform(row: Row, long: Boolean) {
    val value = repo.options.value.text(row.key)
    when (row.key) {
      "files"    -> picker.files()
      "folder"   -> picker.folder()
      "wifi"     -> startActivity(Intent(this, TransferActivity::class.java))
      "encoding" -> chooseEncoding(value)?.let { repo.configure(row.key, it) }
      "pattern"  -> choosePattern(value)?.let { repo.configure(row.key, it) }
    }
  }
}

suspend fun AppCompatActivity.chooseEncoding(before: String): String? {
  val names = encodings.map { it.ifBlank { getString(R.string.auto_detect) } }
  return encodings.getOrNull(choose(this, getString(R.string.encoding), names, encodings.indexOf(before)))
}

suspend fun AppCompatActivity.choosePattern(before: String): String? {
  val value = input(getString(R.string.pattern_input), before) ?: return null
  Regex(value)
  return value
}
