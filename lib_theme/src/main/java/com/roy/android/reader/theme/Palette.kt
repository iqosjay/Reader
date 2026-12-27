package com.roy.android.reader.theme

import android.content.Context
import android.graphics.Color
import androidx.annotation.AttrRes
import androidx.core.graphics.ColorUtils
import com.google.android.material.R as Material
import com.google.android.material.color.MaterialColors

class Palette(context: Context, val seed: Int, val dark: Boolean, val wallpaper: Boolean, val eink: Boolean) {
  private fun role(context: Context, @AttrRes attribute: Int) = MaterialColors.getColor(context, attribute, "Reader")

  val primary = role(context, androidx.appcompat.R.attr.colorPrimary)
  val onPrimary = role(context, Material.attr.colorOnPrimary)
  val primaryContainer = role(context, Material.attr.colorPrimaryContainer)
  val onPrimaryContainer = role(context, Material.attr.colorOnPrimaryContainer)
  val secondaryContainer = role(context, Material.attr.colorSecondaryContainer)
  val onSecondaryContainer = role(context, Material.attr.colorOnSecondaryContainer)
  val secondary = role(context, Material.attr.colorSecondary)
  val onSecondary = role(context, Material.attr.colorOnSecondary)
  val tertiary = role(context, Material.attr.colorTertiary)
  val onTertiary = role(context, Material.attr.colorOnTertiary)
  val tertiaryContainer = role(context, Material.attr.colorTertiaryContainer)
  val onTertiaryContainer = role(context, Material.attr.colorOnTertiaryContainer)
  val action = primary
  val onAction = onPrimary
  val actionText = action
  val actionIcon = action
  val surface = role(context, Material.attr.colorSurface)
  val background = surface
  val containerLowest = role(context, Material.attr.colorSurfaceContainerLowest)
  val containerLow = role(context, Material.attr.colorSurfaceContainerLow)
  val container = role(context, Material.attr.colorSurfaceContainer)
  val containerHigh = role(context, Material.attr.colorSurfaceContainerHigh)
  val containerHighest = role(context, Material.attr.colorSurfaceContainerHighest)
  val text = role(context, Material.attr.colorOnSurface)
  val muted = role(context, Material.attr.colorOnSurfaceVariant)
  val outline = role(context, Material.attr.colorOutline)
  val outlineVariant = role(context, Material.attr.colorOutlineVariant)
  val error = role(context, androidx.appcompat.R.attr.colorError)
  val onError = role(context, Material.attr.colorOnError)
  val brand = container
  val onBrand = text
  val actionControl = primary
  val ink = text
  val tint = secondaryContainer

  companion object {
    val seeds = listOf(
      0xFF4014B8.toInt(),
      0xFF0061A4.toInt(),
      0xFF006B5F.toInt(),
      0xFFA33964.toInt(),
      0xFF8B5000.toInt()
    )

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
