package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Color
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class ThemePaletteEntry(val label: String, val color: Int? = null)

class ThemeViewModel : BaseViewModel() {
  val selectedLabel = MutableStateFlow("")

  suspend fun entries(context: Context): List<ThemePaletteEntry> = withContext(Dispatchers.IO) {
    val names = context.resources.getStringArray(R.array.palette_names)
    val shades = listOf("50", "100", "200", "300", "400", "500", "600", "700", "800", "900", "a100", "a200", "a400", "a700")
    buildList {
      for (family in Palette.families.indices) {
        val name = names[family]
        add(ThemePaletteEntry(name))
        val colors = Palette.colors(context, family)
        for (shade in shades) {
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
