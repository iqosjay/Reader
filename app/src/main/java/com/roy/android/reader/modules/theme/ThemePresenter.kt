package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Color
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.flow.first

internal fun curatedThemes(context: Context) = listOf(
  ThemeChoice(context.getString(R.string.theme_snow), Color.WHITE),
  ThemeChoice(context.getString(R.string.theme_cinnabar), 0xffd32f2f.toInt()),
  ThemeChoice(context.getString(R.string.theme_sakura), 0xffec407a.toInt()),
  ThemeChoice(context.getString(R.string.theme_violet), 0xff8e24aa.toInt()),
  ThemeChoice(context.getString(R.string.theme_indigo), 0xff3f51b5.toInt()),
  ThemeChoice(context.getString(R.string.theme_sky), 0xff1976d2.toInt()),
  ThemeChoice(context.getString(R.string.theme_celadon), 0xff00897b.toInt()),
  ThemeChoice(context.getString(R.string.theme_bamboo), 0xff43a047.toInt()),
  ThemeChoice(context.getString(R.string.theme_amber), 0xffffb300.toInt()),
  ThemeChoice(context.getString(R.string.theme_sunset), 0xfff4511e.toInt()),
  ThemeChoice(context.getString(R.string.theme_coffee), 0xff795548.toInt()),
  ThemeChoice(context.getString(R.string.theme_ink), 0xff212121.toInt())
)

interface ThemeContract {
  interface IView : IBaseView {
    fun showThemes(choices: List<ThemeChoice>, selected: ThemeChoice?, label: String, colors: Palette)
  }
}

class ThemePresenter : BasePresenter<ThemeContract.IView>() {
  override fun onAttach(iv: ThemeContract.IView) {
    observe {
      repo.ready.first { it }
      val context = repo.strings
      val presets = curatedThemes(context)
      repo.options.collect { options ->
        val choices = presets + options.savedThemes()
        val colors = options.palette(context)
        val selected = options.activeChoice(choices, colors.primary)
        val label = selected?.name ?: context.getString(R.string.reader_color_code, colors.primary and 0xffffff)
        iv.showThemes(choices, selected, label, colors)
      }
    }
  }

  private fun Options.activeChoice(choices: List<ThemeChoice>, primary: Int): ThemeChoice? {
    val id = values[PreferenceKeys.THEME_ID]
    return choices.firstOrNull { id == it.id && primary == it.primary }
  }

  fun select(choice: ThemeChoice) {
    val current = repo.options.value
    val next = current.withTheme(choice)
    if (next != current) {
      repo.configure(next)
    }
  }

  fun remove(id: String) {
    repo.configure(repo.options.value.removeTheme(id))
  }

  internal val mode get() = repo.options.value.appearanceMode

  internal fun selectMode(next: AppearanceMode) {
    if (next != mode) {
      repo.configure(PreferenceKeys.THEME_MODE, next.value)
    }
  }

  internal fun preview(choice: ThemeChoice) = repo.options.value.withTheme(choice).palette(repo.strings)

  internal fun preview(mode: AppearanceMode) = repo.options.value.change(PreferenceKeys.THEME_MODE, mode.value).palette(repo.app)
}
