package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.graphics.Color
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.databinding.ActivityReadingBinding
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.inkColor
import com.roy.android.reader.modules.settings.paperColor
import com.roy.android.reader.modules.settings.paperPreset
import com.roy.android.reader.repo
import com.roy.android.reader.util.input
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ReadingThemePanel(
  private val host: AppCompatActivity,
  private val views: ActivityReadingBinding,
  private val model: ReadingViewModel
) {
  private val inks = ReadingColorAdapter(ReadingColor.INK, ::choose)
  private val backgrounds = ReadingColorAdapter(ReadingColor.PAPER, ::choose)
  private var prompt: Job? = null

  init {
    views.let {
      it.inks.setup(inks)
      it.papers.setup(backgrounds)
      it.parchment.setClickAction {
        val repo = host.repo
        repo.configure(repo.options.value.withPaper(ReadingPaper.PARCHMENT.ordinal))
      }
      it.themeRestore.setClickAction {
        val previous = model.previousTheme ?: return@setClickAction
        val repo = host.repo
        repo.restoreReadingTheme(repo.options.value.restoreTheme(previous))
      }
    }
  }

  private fun RecyclerView.setup(colors: ReadingColorAdapter) {
    layoutManager = GridLayoutManager(host, 2, RecyclerView.HORIZONTAL, false)
    adapter = colors
    itemAnimator = null
  }

  fun render(options: Options, colors: SheetColors) {
    // Keep the selected swatch stable when contrast correction or the eye-care tint changes the displayed RGB.
    val fixed = options.flag("readingNight") || options.flag("eink")
    val foreground = if (fixed) colors.ink else options.inkColor
    val parchment = ReadingPaper.PARCHMENT
    val selected = !fixed && parchment == options.paperPreset
    val background = when {
      fixed                                            -> colors.paper
      selected || options.text("texture").isNotBlank() -> null
      else                                             -> options.paperColor
    }
    inks.render(foreground, colors.paper, colors.accent)
    backgrounds.render(background, colors.paper, colors.accent)
    views.parchment.let {
      it.isEnabled = !options.flag("eink")
      colors.swatch(it, selected, parchment.color)
      it.setTextColor(parchment.ink)
      it.iconTint = ColorStateList.valueOf(parchment.ink)
      it.setIconResource(if (selected) R.drawable.ic_palette_check else 0)
    }
    views.themeRestore.isEnabled = model.previousTheme?.let { options.restoreTheme(it) != options } ?: false
  }

  private fun choose(kind: ReadingColor, color: Int?) {
    if (host.isFinishing || host.isDestroyed || !host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || (prompt?.isActive ?: false)) {
      return
    }
    if (null != color) {
      select(kind, color)
      return
    }
    prompt = host.lifecycleScope.launch {
      val options = host.repo.options.value
      val current = when (kind) {
        ReadingColor.INK   -> options.inkColor
        ReadingColor.PAPER -> options.paperColor
      }
      var value = host.getString(R.string.reader_color_code, current and 0xffffff)
      while (host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        value = host.input(host.getString(kind.prompt), value) ?: return@launch
        if (value.matches(Regex("#?[0-9a-fA-F]{6}"))) {
          select(kind, Color.BLACK or value.removePrefix("#").toInt(16))
          return@launch
        }
        host.repo.notice(host.getString(R.string.invalid_color))
      }
    }
  }

  private fun select(kind: ReadingColor, value: Int) {
    val options = host.repo.options.value.change("readingNight", false)
    val next = when (kind) {
      ReadingColor.INK   -> options.change("customInk", value)
      ReadingColor.PAPER -> {
        val preset = ReadingPaper.entries.firstOrNull { null == it.texture && value == it.color }
        val plain = options.change("texture", "")
        if (null != preset) {
          plain.change("paper", preset.ordinal).change("customPaper", "")
        } else {
          plain.change("customPaper", value)
        }
      }
    }
    host.repo.configure(next)
  }

  fun release() {
    prompt?.cancel()
    prompt = null
    views.let {
      it.themeRestore.clearClickAction()
      it.parchment.clearClickAction()
      it.inks.adapter = null
      it.papers.adapter = null
    }
  }
}
