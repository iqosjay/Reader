package com.roy.android.reader.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.json.JSONObject

class Palette(val primary: Int, val accent: Int, val dark: Boolean, val eink: Boolean) {
  // Preserve the selected swatch for the next light session. Night surfaces share its hue.
  private val tintSource = ColorUtils.setAlphaComponent(primary, 255)
  val brand = when {
    eink -> Color.BLACK
    dark -> ColorUtils.blendARGB(0xff121212.toInt(), tintSource, .12f)
    else -> tintSource
  }
  val action = if (eink) { Color.BLACK } else { accent }
  val background = when {
    eink                 -> Color.WHITE
    dark                 -> ColorUtils.blendARGB(0xff121212.toInt(), tintSource, .05f)
    Color.WHITE == brand -> 0xfffaf9f6.toInt()
    else                 -> ColorUtils.blendARGB(0xfffafafa.toInt(), tintSource, .05f)
  }
  val surface = when {
    eink -> Color.WHITE
    dark -> ColorUtils.blendARGB(0xff262626.toInt(), tintSource, .03f)
    else -> ColorUtils.blendARGB(Color.WHITE, tintSource, .02f)
  }
  val text = when {
    eink -> Color.BLACK
    dark -> 0xfff5f5f5.toInt()
    else -> 0xff212121.toInt()
  }
  val muted = when {
    eink -> Color.BLACK
    dark -> 0xffbdbdbd.toInt()
    else -> 0xff616161.toInt()
  }
  val onBrand = onSwatch(brand)
  val onAction = onSwatch(action)
  val actionText = foreground(4.5)
  val actionIcon = foreground(3.0)
  val actionControl get() = actionIcon
  val ink = readable(brand, background)
  val tint = ColorUtils.blendARGB(background, brand, .10f)

  // Raised surfaces are brighter than the page, so they limit contrast only in dark mode.
  private fun foreground(minimum: Double): Int {
    val lighten = dark && !eink
    val base = if (lighten) { surface } else { background }
    if (minimum <= ColorUtils.calculateContrast(action, base)) {
      return action
    }
    val target = if (lighten) { Color.WHITE } else { Color.BLACK }
    // Exact binary fractions keep opaque colors opaque after blendARGB truncates alpha.
    var low = 1
    var high = 256
    while (low < high) {
      val step = (low + high) / 2
      val adjusted = ColorUtils.blendARGB(action, target, step / 256f)
      if (minimum <= ColorUtils.calculateContrast(adjusted, base)) {
        high = step
      } else {
        low = step + 1
      }
    }
    return ColorUtils.blendARGB(action, target, low / 256f)
  }

  companion object {
    private const val PALETTE_FILE = "material.json"
    private val whiteAccent = 0xffdd2c00.toInt() // Deep Orange A700 keeps white FAB icons above 4.5:1.
    private val blackAccent = 0xff26c6da.toInt()
    const val SHADE_700 = "700"
    val shades = listOf("50", "100", "200", "300", "400", "500", "600", SHADE_700, "800", "900", "a100", "a200", "a400", "a700")

    // Keep the full MD2 families for older selections and custom color recommendations.
    private val accents = linkedMapOf(
      "red" to 0xff00897b.toInt(),
      "pink" to 0xff3f51b5.toInt(),
      "purple" to 0xff009688.toInt(),
      "deep-purple" to 0xffffa000.toInt(),
      "indigo" to 0xfff50057.toInt(),
      "blue" to 0xffff5722.toInt(),
      "light-blue" to 0xffd81b60.toInt(),
      "cyan" to 0xfff4511e.toInt(),
      "teal" to 0xfff57c00.toInt(),
      "green" to 0xff673ab7.toInt(),
      "light-green" to 0xff3949ab.toInt(),
      "lime" to 0xff8e24aa.toInt(),
      "yellow" to 0xff303f9f.toInt(),
      "amber" to 0xff1976d2.toInt(),
      "orange" to 0xff1565c0.toInt(),
      "deep-orange" to 0xff00838f.toInt(),
      "brown" to 0xff00796b.toInt(),
      "grey" to 0xff1e88e5.toInt(),
      "blue-grey" to 0xffff8f00.toInt()
    )
    val families = accents.keys.toList()
    private class Swatches(val colors: List<Map<String, Int>>, val accentByColor: Map<Int, Int>)
    @Volatile private var cachedColors: Swatches? = null

    fun colors(context: Context, family: Int): Map<String, Int> = swatches(context).colors[family]

    fun preload(context: Context) {
      swatches(context)
    }

    fun accent(context: Context, primary: Int): Int {
      when (primary) {
        Color.WHITE -> return whiteAccent
        Color.BLACK -> return blackAccent
      }
      val lookup = swatches(context).accentByColor
      lookup[primary]?.let { return it }
      // A restored custom RGB keeps its own primary and borrows only the nearest swatch's accent.
      return lookup.minBy { (color, _) ->
        val red = Color.red(color) - Color.red(primary)
        val green = Color.green(color) - Color.green(primary)
        val blue = Color.blue(color) - Color.blue(primary)
        red * red + green * green + blue * blue
      }.value
    }

    private fun swatches(context: Context): Swatches = cachedColors ?: synchronized(this) {
      cachedColors ?: loadColors(context).also { cachedColors = it }
    }

    private fun loadColors(context: Context): Swatches {
      val data = context.assets.open(PALETTE_FILE).bufferedReader().use { JSONObject(it.readText()) }
      val lookup = linkedMapOf<Int, Int>()
      val entries = accents.map { (family, accent) ->
        val colors = data.getJSONObject(family)
        buildMap<String, Int> {
          for (shade in shades) {
            if (colors.has(shade)) {
              val color = Color.parseColor(colors.getString(shade))
              put(shade, color)
              lookup[color] = accent
            }
          }
        }
      }
      lookup[Color.BLACK] = blackAccent
      lookup[Color.WHITE] = whiteAccent
      return Swatches(entries, lookup)
    }

    fun night(context: Context, mode: Int) = when (mode) {
      1    -> false
      2    -> true
      else -> Configuration.UI_MODE_NIGHT_YES == (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
    }

    fun onSwatch(color: Int): Int {
      val opaque = ColorUtils.setAlphaComponent(color, 255)
      return if (4.5 <= ColorUtils.calculateContrast(Color.WHITE, opaque)) { Color.WHITE } else { Color.BLACK }
    }

    fun contrast(color: Int): Int {
      val opaque = ColorUtils.setAlphaComponent(color, 255)
      return if (ColorUtils.calculateContrast(Color.BLACK, opaque) > ColorUtils.calculateContrast(Color.WHITE, opaque)) {
        Color.BLACK
      } else {
        Color.WHITE
      }
    }

    fun readable(color: Int, background: Int): Int {
      var value = color
      val target = contrast(background)
      repeat(16) {
        if (4.5 <= ColorUtils.calculateContrast(value, background)) {
          return value
        }
        value = ColorUtils.blendARGB(value, target, .2f)
      }
      return target
    }
  }
}
