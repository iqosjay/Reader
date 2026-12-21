package com.roy.android.reader.modules.theme

import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ThemeColorsTest {
  @Test
  fun whiteAndBlackUseTheSameContrastRulesAsOtherSwatches() {
    val white = 0xffffffff.toInt()
    val black = 0xff000000.toInt()
    assertEquals(0xff767676.toInt(), ThemeColors.accent(white, false))
    assertEquals(white, ThemeColors.accent(white, true))
    assertEquals(black, ThemeColors.accent(black, false))
    assertEquals(0xffa1a1a1.toInt(), ThemeColors.accent(black, true))
  }

  @Test
  fun actionColorTracksTheThemeAndDisplayMode() {
    val red = 0xfff44336.toInt()
    val indigo = 0xff3f51b5.toInt()
    val blue = 0xffbbdefb.toInt()
    assertEquals(0xffd93c30.toInt(), ThemeColors.accent(red, false))
    assertEquals(0xfff77c73.toInt(), ThemeColors.accent(red, true))
    assertEquals(indigo, ThemeColors.accent(indigo, false))
    assertEquals(0xff949ed6.toInt(), ThemeColors.accent(indigo, true))
    assertEquals(0xff667989.toInt(), ThemeColors.accent(blue, false))
    assertEquals(blue, ThemeColors.accent(blue, true))
  }

  @Test
  fun selectingAndResettingOnlyUpdateAppThemeOptions() {
    val reading = Options().change(PreferenceKeys.CUSTOM_PAPER, -12345).change(PreferenceKeys.READING_NIGHT, true).change(PreferenceKeys.E_INK, true)
    val legacy = reading.change(PreferenceKeys.THEME_MODE, 2).change(PreferenceKeys.PRIMARY, -1).change(PreferenceKeys.LEGACY_ACCENT, -2)
    val choice = legacy.withThemeColor(0xfff44336.toInt())
    assertFalse(choice.values.containsKey(PreferenceKeys.LEGACY_ACCENT))
    assertEquals(reading.change(PreferenceKeys.THEME_MODE, 2).change(PreferenceKeys.PRIMARY, 0xfff44336.toInt()), choice)
    assertEquals(reading, choice.withDefaultTheme())
    assertEquals(reading, legacy.withDefaultTheme())
  }
}
