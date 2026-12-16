package com.roy.android.reader.modules.settings

import android.graphics.Color
import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.R
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input

class ReadingSettingsActivity : RowsActivity<ReadingSettingsViewModel>() {
  override val model = ReadingSettingsViewModel::class.java
  override val heading = R.string.reading_settings
  private val texture = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, "texture") }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    val key = row.key
    val options = repo.options.value
    when (key) {
      "rules"       -> input(getString(R.string.rules), options.text(key), 8)?.let { repo.configure(key, it) }
      "font"        -> FontActivity.open(this)
      "texture"     -> {
        when (choose(this, row.title, listOf(getString(R.string.local_import), getString(R.string.reset)))) {
          0 -> texture.launch(arrayOf("image/*"))
          1 -> repo.configure(key, "")
        }
      }
      "paperColors" -> {
        val paper = options.number("customPaper", papers[options.setting("paper")])
        val ink = options.number("customInk", 0xff302f29.toInt())
        val background = input(getString(R.string.input_paper), getString(R.string.reader_color_code, paper and 0xffffff)) ?: return
        val foreground = input(getString(R.string.input_ink), getString(R.string.reader_color_code, ink and 0xffffff)) ?: return
        if (!listOf(background, foreground).all { it.matches(Regex("#[0-9a-fA-F]{6}")) }) {
          throw UserMessage(getString(R.string.invalid_color))
        }
        repo.configure(repo.options.value.change("customPaper", Color.parseColor(background))
          .change("customInk", Color.parseColor(foreground)).change("texture", "").change("readingNight", false))
      }
      else          -> chooseSetting(key)
    }
  }
}
