package com.roy.android.reader.modules.theme

import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ThemeColorsTest {
  @Test
  fun aTapAlwaysChoosesAnExplicitModeAndOldBackupsStillResolve() {
    assertEquals(AppearanceMode.FOLLOW_SYSTEM, Options().appearanceMode)
    assertEquals(AppearanceMode.FOLLOW_SYSTEM, AppearanceMode.from(-1))
    assertEquals(AppearanceMode.LIGHT, AppearanceMode.from(1))
    assertEquals(AppearanceMode.DARK, AppearanceMode.from(2))
    assertEquals(AppearanceMode.LIGHT, AppearanceMode.toggle(dark = true))
    assertEquals(AppearanceMode.DARK, AppearanceMode.toggle(dark = false))
    for (mode in AppearanceMode.entries) {
      val saved = Options().change(PreferenceKeys.THEME_MODE, mode.value)
      assertEquals(mode, saved.withThemeColor(-1).appearanceMode)
      assertEquals(AppearanceMode.FOLLOW_SYSTEM, saved.withDefaultTheme().appearanceMode)
    }
  }

  @Test
  fun selectingAColorStoresOnlyTheOriginalPrimary() {
    val exact = 0xff3f51b4.toInt()
    val selected = Options().withThemeColor(exact)
    assertEquals(mapOf(PreferenceKeys.PRIMARY to exact.toString()), selected.values)
    assertEquals(selected, selected.withThemeColor(exact))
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

  @Test
  fun editingAndDeletingSameColorThemesKeepsTheirIdentitiesSeparate() {
    val first = ThemeChoice("One", -1, -4, "one")
    val second = ThemeChoice("Two", -1, id = "two")
    val original = Options().change(PreferenceKeys.THEME_MODE, 2).saveTheme(first).saveTheme(second)
    assertEquals(listOf(second, first), original.savedThemes())
    assertFalse(original.values.containsKey(PreferenceKeys.THEME_ACCENT))
    val renamed = first.copy(name = "今日 \"Book\"", accent = -5)
    val edited = original.saveTheme(renamed)
    assertEquals(listOf(second, renamed), edited.savedThemes())
    assertEquals(-5, edited.number(PreferenceKeys.THEME_ACCENT))
    val remaining = edited.removeTheme("two")
    assertEquals("one", remaining.text(PreferenceKeys.THEME_ID))
    val reset = remaining.removeTheme("one")
    assertEquals(-1, reset.number(PreferenceKeys.PRIMARY))
    assertEquals(AppearanceMode.DARK, reset.appearanceMode)
    assertFalse(reset.values.containsKey(PreferenceKeys.THEME_ACCENT))
    assertFalse(reset.values.containsKey(PreferenceKeys.THEME_ID))
    assertEquals(emptyList<ThemeChoice>(), reset.savedThemes())
  }

  @Test
  fun selectingWhiteOrResettingLeavesPersonalThemesInTheLibrary() {
    val saved = Options().saveTheme(ThemeChoice("Custom", -1, -4, "one"))
    val preset = saved.withThemeColor(-1)
    assertEquals(saved.savedThemes(), preset.savedThemes())
    assertEquals(saved.savedThemes(), saved.withDefaultTheme().savedThemes())
    assertFalse(preset.values.containsKey(PreferenceKeys.THEME_ACCENT))
    assertFalse(preset.values.containsKey(PreferenceKeys.THEME_ID))
  }

  @Test
  fun invalidBackupsSkipUnusableThemesAndDuplicateIds() {
    val invalid = Options().change(PreferenceKeys.SAVED_THEMES, "[broken")
    assertEquals(emptyList<ThemeChoice>(), invalid.savedThemes())
    val mixed = """[null,{},{"id":"x","name":"One","primary":-1},{"id":"x","name":"Two","primary":-2}]"""
    assertEquals(listOf(ThemeChoice("One", -1, id = "x")), invalid.change(PreferenceKeys.SAVED_THEMES, mixed).savedThemes())
  }
}
