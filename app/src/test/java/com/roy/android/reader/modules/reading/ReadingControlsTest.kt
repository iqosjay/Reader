package com.roy.android.reader.modules.reading

import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.modules.settings.turnMode
import com.roy.android.reader.reader.AutoMode
import com.roy.android.reader.reader.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingControlsTest {
  @Test
  fun plainReadingAllowsBackToExitAndMenuConsumesBack() {
    val page = ReadingControls()
    assertFalse(page.interceptBack)
    val menu = page.tap()
    assertEquals(ReadingPanel.MENU, menu.panel)
    assertTrue(menu.interceptBack)
    assertEquals(page, menu.back())
    assertEquals(page, menu.tap())
  }

  @Test
  fun backFromSubpanelsReturnsToSettingsAndOutsideTapResumesReading() {
    for (panel in listOf(ReadingPanel.THEME, ReadingPanel.SPACING)) {
      val subpanel = ReadingControls(panel)
      assertEquals(ReadingPanel.SETTINGS, subpanel.back().panel)
      assertEquals(ReadingControls(), subpanel.back().back())
      assertEquals(ReadingControls(), subpanel.tap())
    }
    assertEquals(ReadingControls(), ReadingControls(ReadingPanel.CATALOG).back())
    assertEquals(ReadingControls(), ReadingControls(ReadingPanel.BRIGHTNESS).back())
  }

  @Test
  fun bothAutomaticModesPauseAndResumeWithoutShowingMainMenu() {
    for (mode in AutoMode.entries) {
      val running = ReadingControls(auto = mode)
      val paused = running.tap()
      assertTrue(running.interceptBack)
      assertFalse(running.paused)
      assertEquals(ReadingPanel.SPEED, paused.panel)
      assertTrue(paused.paused)
      assertEquals(mode, paused.auto)
      assertEquals(paused, running.back())
      assertEquals(running, paused.tap())
      assertEquals(running, paused.back())
    }
  }

  @Test
  fun restPausesAutomaticReadingAndPreservesAnOpenPanel() {
    val auto = ReadingControls(auto = AutoMode.COVER)
    assertEquals(auto.tap(), auto.rest())
    assertEquals(auto, auto.rest().tap())
    assertEquals(ReadingPanel.MENU, ReadingControls().rest().panel)
    for (panel in listOf(ReadingPanel.CATALOG, ReadingPanel.THEME, ReadingPanel.SETTINGS, ReadingPanel.SPACING)) {
      assertEquals(panel, ReadingControls(panel).rest().panel)
    }
  }

  @Test
  fun arcKeepsSavedTurnModesAndHonorsElectronicInk() {
    val defaults = Options()
    val saved = listOf(Mode.CURL, Mode.COVER, Mode.SLIDE, Mode.SCROLL, Mode.INSTANT, Mode.ARC)
    assertEquals(Mode.COVER, defaults.turnMode)
    assertEquals(saved.indices.toList(), settings.getValue("mode").values.sorted())
    saved.forEachIndexed { value, mode ->
      val options = defaults.change("mode", value)
      assertEquals(mode, options.turnMode)
      assertEquals(Mode.INSTANT, options.change("eink", true).turnMode)
    }
  }

  @Test
  fun automaticModeIsIndependentOfManualTurnsAndDefaultsToCover() {
    val base = Options().change("mode", 3)
    assertEquals(AutoMode.COVER, base.autoMode())
    assertEquals(AutoMode.COVER, base.change("autoMode", "unknown").autoMode())
    assertEquals(AutoMode.SCROLL, base.change("mode", 0).change("autoMode", AutoMode.SCROLL.name).autoMode())
  }

  @Test
  fun restoringAThemeKeepsNewTypographyAndRecoversTheImageRevision() {
    val before = Options().change("texture", 125L).change("customInk", -1234).change("size", 20)
    val after = before.withPaper(2).change("size", 24)
    assertEquals("", after.text("texture"))
    assertEquals("", after.text("customInk"))
    assertEquals(before.change("size", 24), after.restoreTheme(before))
  }

  @Test
  fun spacingPresetsPreserveMarginsAndFontSize() {
    val start = Options().change("left", 32).change("size", 18)
    val end = SpacingPreset(8, 8, 12).applyTo(start)
    assertEquals(8, end.number("leading"))
    assertEquals(8, end.number("paragraph"))
    assertEquals(12, end.number("letter"))
    assertEquals(32, end.number("left"))
    assertEquals(18, end.number("size"))
  }
}
