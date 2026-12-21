package com.roy.android.reader

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.modules.theme.ThemeChoice
import com.roy.android.reader.modules.theme.saveTheme
import com.roy.android.reader.modules.theme.savedThemes
import com.roy.android.reader.modules.theme.withDefaultTheme
import com.roy.android.reader.modules.theme.withTheme
import com.roy.android.reader.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemePaletteTest {
  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

  private fun swatches() = buildList {
    for ((index, family) in Palette.families.withIndex()) {
      val colors = Palette.colors(context, index)
      for (shade in Palette.shades) {
        val primary = colors[shade] ?: continue
        add(Triple(index, "$family $shade", primary))
      }
    }
    add(Triple(Palette.families.size, "Black", Color.BLACK))
    add(Triple(Palette.families.size + 1, "White", Color.WHITE))
  }

  @Test
  fun containsAllMaterialColors() {
    val colors = swatches().map { it.third }
    assertEquals(19, Palette.families.size)
    assertEquals(256, colors.size)
    assertEquals(256, colors.distinct().size)
    assertTrue(Color.BLACK in colors)
    assertTrue(Color.WHITE in colors)
  }

  @Test
  fun allShadesUseTheirFamilyAccentAndReadableForegroundsInBothModes() {
    val expected = intArrayOf(
      0x00897b, 0x3f51b5, 0x009688, 0xffa000, 0xf50057, 0xff5722, 0xd81b60,
      0xf4511e, 0xf57c00, 0x673ab7, 0x3949ab, 0x8e24aa, 0x303f9f, 0x1976d2,
      0x1565c0, 0x00838f, 0x00796b, 0x1e88e5, 0xff8f00, 0x26c6da, 0xdd2c00
    )
    for ((family, label, primary) in swatches()) {
      for (mode in 1..2) {
        val colors = Options().change(PreferenceKeys.PRIMARY, primary).change(PreferenceKeys.THEME_MODE, mode).palette(context)
        val bar = if (2 == mode) { ColorUtils.blendARGB(0xff121212.toInt(), primary, .12f) } else { primary }
        assertEquals(label, primary, colors.primary)
        assertEquals(label, bar, colors.brand)
        assertEquals(label, Color.BLACK or expected[family], colors.action)
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.onBrand, colors.brand))
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.onAction, colors.action))
        for (base in intArrayOf(colors.background, colors.surface)) {
          for (text in intArrayOf(colors.text, colors.muted, colors.actionText)) {
            assertTrue(label, 4.5 <= ColorUtils.calculateContrast(text, base))
          }
          assertTrue(label, 3.0 <= ColorUtils.calculateContrast(colors.actionIcon, base))
          assertTrue(label, 3.0 <= ColorUtils.calculateContrast(colors.actionControl, base))
        }
      }
    }
  }

  @Test
  fun whiteUsesWarmPaperAndEInkKeepsMonochromeColors() {
    val light = Options().change(PreferenceKeys.THEME_MODE, 1)
    val theme = light.palette(context)
    assertEquals(Color.WHITE, theme.brand)
    assertEquals(0xfffaf9f6.toInt(), theme.background)
    assertEquals(Color.WHITE, theme.surface)
    assertEquals(0xffdd2c00.toInt(), theme.action)
    assertEquals(Color.WHITE, theme.onAction)
    val dark = light.change(PreferenceKeys.THEME_MODE, 2)
    val night = dark.palette(context)
    assertEquals(ColorUtils.blendARGB(0xff121212.toInt(), Color.WHITE, .12f), night.brand)
    assertEquals(theme.action, night.action)
    assertEquals(Color.WHITE, night.onAction)
    assertEquals(ColorUtils.blendARGB(0xff121212.toInt(), Color.WHITE, .05f), night.background)
    val eink = dark.change(PreferenceKeys.E_INK, true).palette(context)
    assertEquals(Color.WHITE, eink.background)
    assertEquals(Color.WHITE, eink.surface)
    assertEquals(Color.BLACK, eink.action)
    assertEquals(Color.BLACK, eink.actionText)
    assertEquals(Color.BLACK, eink.actionIcon)
  }

  @Test
  fun restoredCustomColorsKeepTheirRgbAndBorrowTheNearestAccent() {
    val custom = 0xff3f51b4.toInt()
    val legacy = Options().change(PreferenceKeys.THEME_MODE, 1).change(PreferenceKeys.PRIMARY, custom).change(PreferenceKeys.LEGACY_ACCENT, Color.GREEN)
    val colors = legacy.palette(context)
    assertEquals(custom, colors.brand)
    assertEquals(0xfff50057.toInt(), colors.action)
    assertEquals(Palette.accent(context, 0xff3f51b5.toInt()), colors.action)
  }

  @Test
  fun savedPhotoColorsSurviveResetAndKeepTheirAccentAtNight() {
    val photo = ThemeChoice("Photo", Color.BLUE, Color.RED, "photo")
    val original = Options().saveTheme(photo)
    val reset = original.withDefaultTheme()
    val restored = reset.savedThemes().single()
    assertEquals(photo, restored)
    assertEquals(Palette.accent(context, Color.WHITE), reset.palette(context).action)
    val night = reset.withTheme(restored).change(PreferenceKeys.THEME_MODE, 2).palette(context)
    assertEquals(Color.BLUE, night.primary)
    assertEquals(ColorUtils.blendARGB(0xff121212.toInt(), Color.BLUE, .12f), night.brand)
    assertEquals(Color.RED, night.action)
  }
}
