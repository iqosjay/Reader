package com.roy.android.reader.modules.reading

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.appcompat.widget.TooltipCompat
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ReadingPlaybackBinding
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.turnMode
import com.roy.android.reader.modules.settings.turnModes
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.repo

internal class PlaybackPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ReadingPlaybackBinding.inflate(LayoutInflater.from(context), this, true)
  private val modes = views.run {
    linkedMapOf(
      curl to Mode.CURL,
      cover to Mode.COVER,
      slide to Mode.SLIDE,
      arc to Mode.ARC,
      scroll to Mode.SCROLL,
      instant to Mode.INSTANT
    )
  }

  fun connect(startAuto: () -> Unit, toggleSpeech: () -> Unit) {
    modes.forEach { (button, mode) ->
      button.run {
        contentDescription = context.getString(turnModes.getValue(mode))
        TooltipCompat.setTooltipText(this, contentDescription)
        setClickAction { context.repo.configure("mode", mode.ordinal) }
      }
    }
    views.run {
      automatic.setClickAction { startAuto() }
      speech.setClickAction { toggleSpeech() }
      more.setClickAction { context.startActivity(Intent(context, ReadingSettingsActivity::class.java)) }
    }
  }

  fun render(page: SettingsPage) {
    val eink = page.options.flag("eink")
    val selected = page.options.turnMode
    modes.forEach { (button, mode) ->
      button.isEnabled = !eink
      page.colors.paint(button, selected == mode)
    }
    views.run {
      speech.run {
        setText(if (page.speaking) R.string.reader_stop_speech else R.string.speak)
        contentDescription = context.getString(if (page.speaking) R.string.speech_stop else R.string.speak)
        TooltipCompat.setTooltipText(this, contentDescription)
      }
      page.colors.paint(automatic)
      page.colors.paint(speech, page.speaking)
      page.colors.paint(more, fill = page.colors.paper)
    }
  }
}
