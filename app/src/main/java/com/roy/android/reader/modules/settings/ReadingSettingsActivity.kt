package com.roy.android.reader.modules.settings

import android.graphics.Color
import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.R
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input

class ReadingSettingsActivity : RowsActivity<ReadingSettingsViewModel>() {
  override val modelClass = ReadingSettingsViewModel::class.java
  override val heading = R.string.reading_settings
  private val texture by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, "texture") }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    val key = row.key
    val options = repo.options.value
    when (key) {
      "rules"       -> host.input(getString(R.string.rules), options.text(key), 8)?.let { repo.configure(key, it) }
      "font"        -> push(FontActivity::class.java)
      "texture"     -> {
        when (host.choose(viewLifecycleOwner, row.title, listOf(getString(R.string.local_import), getString(R.string.reset)))) {
          0 -> texture.launch(arrayOf("image/*"))
          1 -> repo.configure(key, "")
        }
      }
      "paperColors" -> {
        val paper = options.paperColor
        val ink = options.inkColor
        val background = host.input(getString(R.string.input_paper), getString(R.string.reader_color_code, paper and 0xffffff)) ?: return
        val foreground = host.input(getString(R.string.input_ink), getString(R.string.reader_color_code, ink and 0xffffff)) ?: return
        if (!listOf(background, foreground).all { it.matches(Regex("#[0-9a-fA-F]{6}")) }) {
          throw UserMessage(getString(R.string.invalid_color))
        }
        repo.configure(repo.options.value.change("customPaper", Color.parseColor(background))
          .change("customInk", Color.parseColor(foreground)).change("texture", "").change("readingNight", false))
      }
      else          -> host.chooseSetting(key, viewLifecycleOwner)
    }
  }
}
