package com.roy.android.reader.modules.reading

import com.roy.android.reader.database.Options
import com.roy.android.reader.reader.AutoMode

enum class ReadingPanel {
  PAGE, MENU, CATALOG, BRIGHTNESS, SETTINGS, SPACING, THEME, SPEED
}

data class ReadingControls(
  val panel: ReadingPanel = ReadingPanel.PAGE,
  val auto: AutoMode? = null
) {
  val paused get() = ReadingPanel.PAGE != panel
  val interceptBack get() = paused || null != auto

  fun tap() = when {
    paused       -> copy(panel = ReadingPanel.PAGE)
    null != auto -> copy(panel = ReadingPanel.SPEED)
    else         -> copy(panel = ReadingPanel.MENU)
  }

  fun rest() = if (paused) this else tap()

  fun back() = when (panel) {
    ReadingPanel.SPACING, ReadingPanel.THEME -> copy(panel = ReadingPanel.SETTINGS)
    ReadingPanel.PAGE                        -> tap()
    else                                     -> copy(panel = ReadingPanel.PAGE)
  }
}

internal fun Options.autoMode() = if (AutoMode.SCROLL.name == text("autoMode")) AutoMode.SCROLL else AutoMode.COVER

internal fun Options.withPaper(index: Int) = change("paper", index)
  .change("readingNight", false).change("customPaper", "").change("customInk", "").change("texture", "")

internal fun Options.restoreTheme(previous: Options): Options {
  val keys = setOf("readingNight", "paper", "customPaper", "customInk", "texture")
  return Options(values - keys + previous.values.filterKeys { it in keys })
}
