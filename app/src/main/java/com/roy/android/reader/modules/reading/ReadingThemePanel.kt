package com.roy.android.reader.modules.reading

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
import com.roy.android.reader.modules.settings.papers
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.repo
import com.roy.android.reader.util.input
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ReadingThemePanel(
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

  fun render(options: Options, paper: Int, ink: Int, accent: Int) {
    // Keep the selected swatch stable when contrast correction or the eye-care tint changes the displayed RGB.
    val fixed = options.flag("readingNight") || options.flag("eink")
    val foreground = if (fixed) ink else options.number("customInk", 0xff302f29.toInt())
    val background = when {
      fixed                                -> paper
      options.text("texture").isNotBlank() -> null
      else                                 -> options.number("customPaper", papers[options.setting("paper")])
    }
    inks.render(foreground, paper, accent)
    backgrounds.render(background, paper, accent)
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
        ReadingColor.INK   -> options.number("customInk", 0xff302f29.toInt())
        ReadingColor.PAPER -> options.number("customPaper", papers[options.setting("paper")])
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
        val index = papers.indexOf(value)
        val plain = options.change("texture", "")
        if (0 <= index) {
          plain.change("paper", index).change("customPaper", "")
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
      it.inks.adapter = null
      it.papers.adapter = null
    }
  }
}
