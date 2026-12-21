package com.roy.android.reader.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.json.JSONObject

class Palette(val primary: Int, val accent: Int, val dark: Boolean, val eink: Boolean) {
  val background = when {
    eink -> Color.WHITE
    dark -> 0xff141817.toInt()
    else -> 0xfff8f9f6.toInt()
  }
  val surface = if (dark && !eink) { 0xff202523.toInt() } else { Color.WHITE }
  val text = if (dark && !eink) { 0xfff1f4ef.toInt() } else { 0xff192621.toInt() }
  val muted = ColorUtils.blendARGB(text, background, .29f)
  val brand = if (eink) { Color.BLACK } else { primary }
  val action = if (eink) { Color.BLACK } else { accent }
  val onBrand = onSwatch(brand)
  val onAction = onSwatch(action)
  val ink = readable(brand, background)
  val tint = ColorUtils.blendARGB(background, brand, .10f)

  companion object {
    private const val PALETTE_FILE = "material.json"
    const val SHADE_700 = "700"
    val shades = listOf("50", "100", "200", "300", "400", "500", "600", SHADE_700, "800", "900", "a100", "a200", "a400", "a700")

    @Volatile private var cachedColors: List<Map<String, Int>>? = null
    val families = listOf("red", "pink", "purple", "deep-purple", "indigo", "blue", "light-blue", "cyan", "teal", "green",
      "light-green", "lime", "yellow", "amber", "orange", "deep-orange", "brown", "grey", "blue-grey")

    fun colors(context: Context, family: Int): Map<String, Int> {
      val palette = cachedColors ?: loadColors(context).also { cachedColors = it }
      return palette[family]
    }

    private fun loadColors(context: Context): List<Map<String, Int>> {
      val data = context.assets.open(PALETTE_FILE).bufferedReader().use { JSONObject(it.readText()) }
      return families.map { family ->
        val colors = data.getJSONObject(family)
        colors.keys().asSequence().associateWith { Color.parseColor(colors.getString(it)) }
      }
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
