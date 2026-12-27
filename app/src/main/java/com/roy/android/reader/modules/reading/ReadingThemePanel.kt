package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.graphics.Color
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.ColorCode
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.inkColor
import com.roy.android.reader.modules.settings.paperColor
import com.roy.android.reader.modules.settings.paperPreset
import com.roy.android.reader.util.input
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ReadingThemePanel(
  private val page: ReadingActivity,
  private val views: ReadingSurface,
  private val presenter: ReadingPresenter
) {
  private val host = page.host
  private val inks = ReadingColorAdapter(ReadingColor.INK).apply { this.onChoose = ::choose }
  private val backgrounds = ReadingColorAdapter(ReadingColor.PAPER).apply { this.onChoose = ::choose }
  private var prompt: Job? = null

  init {
    views.let {
      it.inks.setup(inks)
      it.papers.setup(backgrounds)
      it.parchment.setClickAction {
        presenter.choosePaper(ReadingPaper.PARCHMENT.ordinal)
      }
      it.themeRestore.setClickAction { presenter.restoreTheme() }
    }
  }

  private fun RecyclerView.setup(colors: ReadingColorAdapter) {
    layoutManager = GridLayoutManager(host, 2, RecyclerView.HORIZONTAL, false)
    adapter = colors
    itemAnimator = null
  }

  fun render(options: Options, colors: SheetColors) {
    // Keep the selected swatch stable when contrast correction or the eye-care tint changes the displayed RGB.
    val fixed = options.flag(PreferenceKeys.READING_NIGHT) || options.flag(PreferenceKeys.E_INK)
    val foreground = if (fixed) { colors.ink } else { options.inkColor }
    val parchment = ReadingPaper.PARCHMENT
    val selected = !fixed && parchment == options.paperPreset
    val background = when {
      fixed                                                         -> colors.paper
      selected || options.text(PreferenceKeys.TEXTURE).isNotBlank() -> null
      else                                                          -> options.paperColor
    }
    inks.render(foreground, colors.paper, colors.accent)
    backgrounds.render(background, colors.paper, colors.accent)
    views.let { panel ->
      panel.parchment.let {
        it.isEnabled = !options.flag(PreferenceKeys.E_INK)
        colors.swatch(it, selected, parchment.color)
        it.setTextColor(parchment.ink)
        it.iconTint = ColorStateList.valueOf(parchment.ink)
        it.setIconResource(if (selected) { R.drawable.ic_palette_check } else { 0 })
      }
      panel.themeRestore.isEnabled = presenter.canRestoreTheme(options)
    }
  }

  private fun choose(kind: ReadingColor, color: Int?) {
    if (!page.isResumed || page.isFinishing || (prompt?.isActive ?: false)) {
      return
    }
    if (null != color) {
      presenter.chooseColor(kind, color)
      return
    }
    prompt = page.viewLifecycleOwner.lifecycleScope.launch {
      val options = presenter.options
      val current = when (kind) {
        ReadingColor.INK   -> options.inkColor
        ReadingColor.PAPER -> options.paperColor
      }
      var value = host.getString(R.string.reader_color_code, current and 0xffffff)
      while (page.isResumed && !page.isFinishing) {
        value = host.input(host.getString(kind.prompt), value) ?: return@launch
        if (ColorCode.optionalPrefix.matches(value)) {
          presenter.chooseColor(kind, Color.BLACK or value.removePrefix(ColorCode.PREFIX).toInt(16))
          return@launch
        }
        presenter.notice(host.getString(R.string.invalid_color))
      }
    }
  }

  fun release() {
    prompt?.cancel()
    prompt = null
    inks.onChoose = null
    backgrounds.onChoose = null
    views.let {
      it.themeRestore.clearClickAction()
      it.parchment.clearClickAction()
      it.inks.adapter = null
      it.papers.adapter = null
    }
  }
}
