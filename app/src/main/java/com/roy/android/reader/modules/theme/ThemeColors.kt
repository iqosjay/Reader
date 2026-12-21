package com.roy.android.reader.modules.theme

import android.graphics.Color
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// A missing ID denotes a preset. A missing accent keeps the automatic recommendation live.
data class ThemeChoice(val name: String, val primary: Int, val accent: Int? = null, val id: String? = null)

private const val ID = "id"
private const val NAME = "name"
private const val PRIMARY = "primary"
private const val ACCENT = "accent"
private val activeKeys = setOf(PreferenceKeys.PRIMARY, PreferenceKeys.LEGACY_ACCENT, PreferenceKeys.THEME_ID, PreferenceKeys.THEME_ACCENT)

internal fun Options.withThemeColor(color: Int) = copy(values = values - activeKeys + (PreferenceKeys.PRIMARY to color.toString()))

internal fun Options.withDefaultTheme() = copy(values = values - activeKeys - PreferenceKeys.THEME_MODE)

internal fun Options.withTheme(choice: ThemeChoice): Options {
  var next = withThemeColor(choice.primary)
  choice.id?.let { next = next.change(PreferenceKeys.THEME_ID, it) }
  choice.accent?.let { next = next.change(PreferenceKeys.THEME_ACCENT, it) }
  return next
}

internal fun Options.savedThemes(): List<ThemeChoice> {
  val source = text(PreferenceKeys.SAVED_THEMES)
  if (source.isBlank()) {
    return emptyList()
  }
  val themes = try {
    JSONArray(source)
  } catch (x: Throwable) {
    if (x !is JSONException) {
      throw x
    }
    return emptyList()
  }
  val seen = hashSetOf<String>()
  return buildList {
    for (index in 0 until themes.length()) {
      val row = themes.optJSONObject(index) ?: continue
      val id = row.opt(ID) as? String ?: continue
      val name = row.opt(NAME) as? String ?: continue
      val primary = row.optString(PRIMARY).toIntOrNull() ?: continue
      if (id.isBlank() || name.isBlank() || !seen.add(id)) {
        continue
      }
      val accent = row.optString(ACCENT).toIntOrNull()?.or(Color.BLACK)
      add(ThemeChoice(name, primary or Color.BLACK, accent, id))
    }
  }
}

private fun Options.withSavedThemes(themes: List<ThemeChoice>): Options {
  val rows = JSONArray()
  for (theme in themes) {
    val row = JSONObject().put(ID, requireNotNull(theme.id)).put(NAME, theme.name).put(PRIMARY, theme.primary)
    theme.accent?.let { row.put(ACCENT, it) }
    rows.put(row)
  }
  return change(PreferenceKeys.SAVED_THEMES, rows.toString())
}

internal fun Options.saveTheme(theme: ThemeChoice): Options {
  val themes = savedThemes().toMutableList()
  val index = themes.indexOfFirst { it.id == theme.id }
  if (0 <= index) {
    themes[index] = theme
  } else {
    themes.add(0, theme)
  }
  return withSavedThemes(themes).withTheme(theme)
}

internal fun Options.removeTheme(id: String): Options {
  val next = withSavedThemes(savedThemes().filterNot { it.id == id })
  return if (id == text(PreferenceKeys.THEME_ID)) { next.withThemeColor(Color.WHITE) } else { next }
}
