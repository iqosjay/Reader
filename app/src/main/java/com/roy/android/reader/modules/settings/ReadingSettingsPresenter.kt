package com.roy.android.reader.modules.settings

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.ListPresenter
import kotlinx.coroutines.flow.map

class ReadingSettingsPresenter : ListPresenter() {
  val rules get() = repo.options.value.text(PreferenceKeys.RULES)
  val paper get() = colorCode(repo.options.value.paperColor)
  val ink get() = colorCode(repo.options.value.inkColor)

  private fun colorCode(color: Int) = repo.strings.getString(R.string.reader_color_code, color and 0xffffff)

  fun saveRules(text: String) = repo.configure(PreferenceKeys.RULES, text)

  fun importTexture(uri: Uri) = repo.asset(uri, PreferenceKeys.TEXTURE)

  fun resetTexture() = repo.configure(PreferenceKeys.TEXTURE, "")

  fun setPaperColors(background: String, foreground: String) {
    if (!ColorCode.full.matches(background) || !ColorCode.full.matches(foreground)) {
      throw UserMessage(repo.strings.getString(R.string.invalid_color))
    }
    val options = repo.options.value
      .change(PreferenceKeys.CUSTOM_PAPER, Color.parseColor(background))
      .change(PreferenceKeys.CUSTOM_INK, Color.parseColor(foreground))
      .change(PreferenceKeys.TEXTURE, "")
      .change(PreferenceKeys.READING_NIGHT, false)
    repo.configure(options)
  }

  override fun rows(repo: Repository, args: Bundle) = repo.options.map { it.readingRows(repo.strings) }
}
