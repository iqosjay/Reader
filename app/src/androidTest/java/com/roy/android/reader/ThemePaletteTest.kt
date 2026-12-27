package com.roy.android.reader

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.color.DynamicColors
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.modules.theme.AppearanceMode
import com.roy.android.reader.modules.theme.withSeed
import com.roy.android.reader.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemePaletteTest {
  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

  @Test
  fun allTonalSchemesHaveLegibleTextAndDistinctSurfaces() {
    val primary = mutableSetOf<Int>()
    for (seed in Palette.seeds) {
      for (mode in listOf(AppearanceMode.LIGHT, AppearanceMode.DARK)) {
        val options = Options().withSeed(seed).change(PreferenceKeys.THEME_MODE, mode.value)
        val colors = options.palette(context)
        assertSame(colors, options.change(PreferenceKeys.FONT_SIZE, 24).palette(context))
        assertEquals(AppearanceMode.DARK == mode, colors.dark)
        assertEquals(seed, colors.seed)
        assertTrue(primary.add(colors.primary))
        assertTrue(colors.brand != colors.background)
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.text, colors.background))
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.onBrand, colors.brand))
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.onPrimary, colors.primary))
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.onPrimaryContainer, colors.primaryContainer))
        assertTrue(4.5 <= ColorUtils.calculateContrast(colors.muted, colors.surface))
      }
    }
  }

  @Test
  fun wallpaperCanBeTemporarilyDisabledByEink() {
    val options = Options().withSeed(Palette.seeds[1])
      .change(PreferenceKeys.THEME_MODE, AppearanceMode.DARK.value).change(PreferenceKeys.WALLPAPER, true)
    val active = options.palette(context)
    assertEquals(DynamicColors.isDynamicColorAvailable(), active.wallpaper)
    assertTrue(active.dark)
    val mono = options.change(PreferenceKeys.E_INK, true).palette(context)
    assertTrue(mono.eink)
    assertFalse(mono.wallpaper)
    assertFalse(mono.dark)
    assertEquals(Color.WHITE, mono.surface)
    assertEquals(Color.BLACK, mono.text)
    assertEquals(Color.BLACK, mono.action)
    assertEquals(Palette.seeds[1], options.change(PreferenceKeys.WALLPAPER, false).palette(context).seed)
  }
}
