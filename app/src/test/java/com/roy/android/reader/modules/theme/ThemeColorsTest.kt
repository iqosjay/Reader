package com.roy.android.reader.modules.theme

import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ThemeColorsTest {
  @Test
  fun displayModesAndPresetOrderMatchTheGallery() {
    assertEquals(AppearanceMode.FOLLOW_SYSTEM, Options().appearanceMode)
    assertEquals(AppearanceMode.FOLLOW_SYSTEM, AppearanceMode.from(-1))
    assertEquals(listOf(AppearanceMode.LIGHT, AppearanceMode.FOLLOW_SYSTEM, AppearanceMode.DARK), AppearanceMode.entries)
    assertEquals(5, Palette.seeds.distinct().size)
  }

  @Test
  fun choosingAPresetExitsWallpaperWithoutChangingTheMode() {
    for (mode in AppearanceMode.entries) {
      val system = Options().change(PreferenceKeys.THEME_MODE, mode.value).change(PreferenceKeys.WALLPAPER, true)
      val selected = system.withSeed(Palette.seeds.last())
      assertEquals(mode, selected.appearanceMode)
      assertFalse(selected.flag(PreferenceKeys.WALLPAPER))
      assertEquals(Palette.seeds.last(), selected.number(PreferenceKeys.THEME_SEED))
    }
  }

  @Test
  fun resettingTheInterfacePreservesReadingPreferences() {
    val reading = Options().change(PreferenceKeys.PAPER, 2).change(PreferenceKeys.FONT_SIZE, 24).change(PreferenceKeys.E_INK, true)
    val night = reading.withSeed(Palette.seeds.last()).change(PreferenceKeys.THEME_MODE, AppearanceMode.DARK.value)
    assertEquals(reading, night.change(PreferenceKeys.WALLPAPER, true).withDefaultTheme())
  }
}
