package com.roy.android.reader.modules.reading

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ReadingPlaybackBinding
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.repo

internal class PlaybackPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ReadingPlaybackBinding.inflate(LayoutInflater.from(context), this, true)
  private val modes = views.run { listOf(curl, cover, slide, scroll, instant) }

  fun connect(startAuto: () -> Unit, toggleSpeech: () -> Unit) {
    modes.forEachIndexed { index, button ->
      button.setClickAction { context.repo.configure("mode", index) }
    }
    views.run {
      automatic.setClickAction { startAuto() }
      speech.setClickAction { toggleSpeech() }
      more.setClickAction { context.startActivity(Intent(context, ReadingSettingsActivity::class.java)) }
    }
  }

  fun render(page: SettingsPage) {
    val eink = page.options.flag("eink")
    val selected = if (eink) modes.lastIndex else page.options.setting("mode")
    modes.forEachIndexed { index, button ->
      button.isEnabled = !eink
      page.colors.paint(button, selected == index)
    }
    views.run {
      speech.setText(if (page.speaking) R.string.speech_stop else R.string.speak)
      page.colors.paint(automatic)
      page.colors.paint(speech, page.speaking)
      page.colors.paint(more, fill = page.colors.paper)
    }
  }
}
