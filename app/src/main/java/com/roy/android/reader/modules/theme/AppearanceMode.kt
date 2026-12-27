package com.roy.android.reader.modules.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.R as Material
import com.google.android.material.color.DynamicColors
import com.roy.android.reader.R
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.theme.Palette

internal enum class AppearanceMode(val value: Int, @get:StringRes val label: Int) {
  LIGHT(1, R.string.light),
  FOLLOW_SYSTEM(0, R.string.follow_system),
  DARK(2, R.string.dark);

  companion object {
    fun from(value: Int) = entries.firstOrNull { value == it.value } ?: FOLLOW_SYSTEM
  }
}

internal val Options.appearanceMode get() = AppearanceMode.from(number(PreferenceKeys.THEME_MODE))

internal fun Options.withDefaultTheme() = copy(values = values - PreferenceKeys.THEME_MODE - PreferenceKeys.THEME_SEED - PreferenceKeys.WALLPAPER)

internal fun Options.withSeed(seed: Int) = change(PreferenceKeys.THEME_SEED, seed).change(PreferenceKeys.WALLPAPER, false)

internal fun Options.appearance(context: Context): Appearance {
  // The host may still be running in a previously forced mode.
  val system = context.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
  val night = when (appearanceMode) {
    AppearanceMode.LIGHT         -> false
    AppearanceMode.FOLLOW_SYSTEM -> Configuration.UI_MODE_NIGHT_YES == system
    AppearanceMode.DARK          -> true
  }
  val eink = flag(PreferenceKeys.E_INK)
  val seed = number(PreferenceKeys.THEME_SEED).takeIf { it in Palette.seeds } ?: Palette.seeds.first()
  val wallpaper = !eink && flag(PreferenceKeys.WALLPAPER) && DynamicColors.isDynamicColorAvailable()
  return Appearance(seed, !eink && night, wallpaper, eink)
}

internal data class Appearance(val seed: Int, val dark: Boolean, val wallpaper: Boolean, val eink: Boolean) {
  val overlay get() = when {
    eink      -> R.style.ReaderEink
    wallpaper -> Material.style.ThemeOverlay_Material3_DynamicColors_DayNight
    else      -> overlays[Palette.seeds.indexOf(seed)]
  }

  fun palette(context: Context): Palette = synchronized(cache) {
    // Keep only resolved colors. Neither a window nor a themed context survives in this cache.
    cache.getOrPut(this) { Palette(ReaderTheme(context.applicationContext, this), seed, dark, wallpaper, eink) }
  }

  companion object {
    private val overlays = listOf(0, R.style.ReaderOcean, R.style.ReaderTeal, R.style.ReaderRose, R.style.ReaderAmber)
    private val cache = mutableMapOf<Appearance, Palette>()

    fun invalidateWallpaper() {
      synchronized(cache) {
        cache.keys.removeAll { it.wallpaper }
      }
    }
  }
}

internal class ReaderTheme(base: Context, val appearance: Appearance) : ContextThemeWrapper(base, R.style.Theme_Reader) {
  init {
    applyOverrideConfiguration(Configuration().apply {
      this.uiMode = if (appearance.dark) { Configuration.UI_MODE_NIGHT_YES } else { Configuration.UI_MODE_NIGHT_NO }
    })
    if (0 != appearance.overlay) {
      theme.applyStyle(appearance.overlay, true)
    }
  }
}
