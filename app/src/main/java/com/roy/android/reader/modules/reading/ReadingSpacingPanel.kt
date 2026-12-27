package com.roy.android.reader.modules.reading

import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.theme.Palette

internal class ReadingSpacingPanel(host: AppCompatActivity, private val views: ReadingSurface, presenter: ReadingPresenter) {
  private val keys = listOf(
    PreferenceKeys.LINE_SPACING, PreferenceKeys.PARAGRAPH_SPACING, PreferenceKeys.LETTER_SPACING, PreferenceKeys.INDENT,
    PreferenceKeys.LEFT_MARGIN, PreferenceKeys.RIGHT_MARGIN, PreferenceKeys.TOP_MARGIN, PreferenceKeys.BOTTOM_MARGIN
  )
  private val adapter = ReadingSpacingAdapter().apply { this.onChange = presenter::setSpacing }

  init {
    views.let { panel ->
      panel.spacingOptions.let {
        it.layoutManager = LinearLayoutManager(host)
        it.itemAnimator = null
      }
      panel.spacingReset.setClickAction {
        presenter.resetSpacing(keys)
      }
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
    adapter.onChange = null
    views.let { panel ->
      panel.spacingReset.clearClickAction()
      panel.spacingOptions.adapter = null
    }
  }
}
