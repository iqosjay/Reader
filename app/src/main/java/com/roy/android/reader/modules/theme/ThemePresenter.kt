package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Color
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class ThemePaletteEntry(val label: String, val color: Int? = null)

internal class ThemePreview(val colors: Palette, val index: Int, val label: String)

interface ThemeContract {
  interface IView : IBaseView {
    fun showEntries(entries: List<ThemePaletteEntry>)
    fun showSelection(index: Int, label: String, textColor: Int)
  }
}

class ThemePresenter : BasePresenter<ThemeContract.IView>() {
  private var swatches = emptyList<ThemePaletteEntry>()

  override fun onAttach(iv: ThemeContract.IView) {
    observe {
      repo.ready.first { it }
      swatches = entries(repo.strings)
      this@ThemePresenter.iv?.showEntries(swatches)
      updateSelection(repo.options.value.palette(repo.strings))
    }
  }

  override fun onDetach() {
    // The next page instance may be using a different locale and an empty adapter.
    swatches = emptyList()
  }

  fun select(color: Int) {
    val current = repo.options.value
    val next = current.withThemeColor(color)
    if (next != current) {
      repo.configure(next)
    }
  }

  fun reset() {
    val defaults = repo.options.value.withDefaultTheme()
    repo.configure(defaults)
    // Reset should scroll to the default family even if the selection did not change.
    updateSelection(defaults.palette(repo.strings))
  }

  internal fun preview(color: Int) = selection(repo.options.value.withThemeColor(color).palette(repo.strings))

  private fun selection(colors: Palette): ThemePreview {
    val index = swatches.indexOfFirst { colors.primary == it.color }
    val label = swatches.getOrNull(index)?.label ?: repo.strings.getString(R.string.reader_color_code, colors.primary and 0xffffff)
    return ThemePreview(colors, index, label)
  }

  fun updateSelection(colors: Palette) {
    if (swatches.isNotEmpty()) {
      selection(colors).let { iv?.showSelection(it.index, it.label, colors.text) }
    }
  }

  suspend fun entries(context: Context): List<ThemePaletteEntry> = withContext(Dispatchers.IO) {
    val names = context.resources.getStringArray(R.array.palette_names)
    buildList {
      for (family in Palette.families.indices) {
        val name = names[family]
        add(ThemePaletteEntry(name))
        val colors = Palette.colors(context, family)
        for (shade in Palette.shades) {
          val color = colors[shade] ?: continue
          add(ThemePaletteEntry(context.getString(R.string.swatch_label, name, shade.uppercase()), color))
        }
      }
      for ((resource, color) in listOf(R.string.black to Color.BLACK, R.string.white to Color.WHITE)) {
        val name = context.getString(resource)
        add(ThemePaletteEntry(name))
        add(ThemePaletteEntry(name, color))
      }
    }
  }
}
