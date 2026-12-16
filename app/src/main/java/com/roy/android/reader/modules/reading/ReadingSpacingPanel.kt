package com.roy.android.reader.modules.reading

import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.databinding.ActivityReadingBinding
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette

class ReadingSpacingPanel(host: AppCompatActivity, private val views: ActivityReadingBinding) {
  private val keys = listOf("leading", "paragraph", "letter", "indent", "left", "right", "top", "bottom")
  private val adapter = ReadingSpacingAdapter { key, value ->
    if (value != host.repo.options.value.setting(key)) {
      host.repo.configure(key, value)
    }
  }

  init {
    views.spacingOptions.let {
      it.layoutManager = LinearLayoutManager(host)
      it.itemAnimator = null
    }
    views.spacingReset.setClickAction {
      val current = host.repo.options.value
      host.repo.configure(current.copy(values = current.values - keys))
    }
  }

  fun render(options: Options, paper: Int, ink: Int, accent: Int) {
    val active = Palette.readable(accent, paper)
    val track = ColorUtils.blendARGB(paper, ink, .24f)
    adapter.updateItems(keys.map { key -> ReadingSpacingRow(key, options.setting(key), ink, active, track) })
    views.spacingOptions.let {
      if (null == it.adapter) {
        it.adapter = adapter
      }
    }
  }

  fun release() {
    views.spacingReset.clearClickAction()
    views.spacingOptions.adapter = null
  }
}
