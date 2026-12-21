package com.roy.android.reader.modules.theme

import android.graphics.Color
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import kotlin.math.pow

// Older backups can still have an independent accent. It no longer determines any color.
internal fun Options.withThemeColor(color: Int) = copy(values = values - PreferenceKeys.LEGACY_ACCENT + (PreferenceKeys.PRIMARY to color.toString()))

internal fun Options.withDefaultTheme() = copy(values = values - setOf(PreferenceKeys.PRIMARY, PreferenceKeys.LEGACY_ACCENT, PreferenceKeys.THEME_MODE))

internal object ThemeColors {
  private const val MIN_CONTRAST = 4.5
  private val linear = DoubleArray(256) { channel ->
    val value = channel / 255.0
    if (.04045 >= value) { value / 12.92 } else { ((value + .055) / 1.055).pow(2.4) }
  }

  fun accent(primary: Int, dark: Boolean): Int {
    // Match the palette's contrast targets on white and on elevated dark surfaces (#383838).
    val threshold = if (dark) { (linear[0x38] + .05) * MIN_CONTRAST - .05 } else { 1.05 / MIN_CONTRAST - .05 }
    val target = if (dark) { 255 } else { 0 }
    fun blend(step: Int): Int {
      fun channel(shift: Int): Int {
        val source = (primary ushr shift) and 255
        return (source * (255 - step) + target * step + 127) / 255
      }
      return Color.BLACK or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
    // The smallest 8-bit blend keeps every already readable swatch unchanged.
    var low = 0
    var high = 255
    while (low < high) {
      val step = (low + high) / 2
      val color = blend(step)
      val luminance = .2126 * linear[(color ushr 16) and 255] + .7152 * linear[(color ushr 8) and 255] + .0722 * linear[color and 255]
      val readable = if (dark) { threshold <= luminance } else { threshold >= luminance }
      if (readable) {
        high = step
      } else {
        low = step + 1
      }
    }
    return blend(low)
  }
}
