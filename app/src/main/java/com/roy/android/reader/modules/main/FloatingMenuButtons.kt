package com.roy.android.reader.modules.main

import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.graphics.ColorUtils
import androidx.core.view.isInvisible
import com.google.android.material.R as Material
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt

internal class FloatingMenuButtons(private val context: Context) {
  private lateinit var colors: Palette
  private val icon = Matrix()
  private val shape = GradientDrawable()

  private fun ripple(shape: GradientDrawable, ink: Int) = RippleDrawable(
    ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 40)), shape, null
  )

  val main = AppCompatImageButton(context, null, 0).apply {
    this.scaleType = ImageView.ScaleType.MATRIX
    this.setImageResource(R.drawable.ic_add)
    this.isFocusable = true
  }
  private val depth = StateListAnimator().apply {
    val view = main
    this.addState(intArrayOf(android.R.attr.state_pressed), ObjectAnimator.ofFloat(view, View.TRANSLATION_Z, 2.dpf).setDuration(80L))
    this.addState(intArrayOf(), ObjectAnimator.ofFloat(view, View.TRANSLATION_Z, 0f).setDuration(160L))
  }

  // Keep the 24 dp glyph centered while the container changes shape in place.
  fun morph(progress: Float) {
    main.run {
      if (0 >= width) {
        return
      }
      shape.cornerRadius = 16.dpf + (width / 2f - 16.dpf) * progress
      // A white container would disappear against the white e-ink page without a shadow.
      val tone = if (colors.eink) { 1f } else { progress }
      shape.setColor(ColorUtils.blendARGB(colors.primaryContainer, colors.primary, tone))
      invalidateOutline()
      setColorFilter(ColorUtils.blendARGB(colors.onPrimaryContainer, colors.onPrimary, tone))
      icon.run {
        setTranslate(-drawable.intrinsicWidth / 2f, -drawable.intrinsicHeight / 2f)
        postRotate(45f * progress)
        postTranslate(width / 2f, height / 2f)
      }
      imageMatrix = icon
    }
  }

  fun action(@DrawableRes image: Int, @StringRes label: Int, clicked: () -> Unit) = AppCompatButton(context, null, 0).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_TitleMedium)
    this.setText(label)
    this.isAllCaps = false
    this.gravity = Gravity.CENTER
    this.setCompoundDrawablesRelativeWithIntrinsicBounds(image, 0, 0, 0)
    this.compoundDrawablePadding = 8.dpi
    this.minHeight = 56.dpi
    this.setPaddingRelative(24.dpi + Capsule.extra, 8.dpi, 24.dpi, 8.dpi)
    this.outlineProvider = Capsule()
    this.clipToOutline = true
    this.isFocusable = true
    this.setOnClickListener { clicked() }
  }

  fun paint(palette: Palette, vararg actions: AppCompatButton) {
    colors = palette
    val ink = if (colors.eink) { colors.onPrimary } else { colors.onPrimaryContainer }
    main.let {
      it.background = ripple(shape, ink)
      it.stateListAnimator = if (colors.eink) { null } else { depth }
      it.translationZ = 0f
      it.elevation = if (colors.eink) { 0f } else { 6.dpf }
    }
    for (action in actions) {
      action.let {
        it.setTextColor(ink)
        it.compoundDrawablesRelative[0]?.mutate()?.setTint(ink)
        val surface = GradientDrawable().apply { this.setColor(if (palette.eink) { palette.primary } else { palette.primaryContainer }) }
        it.background = ripple(surface, ink)
      }
    }
  }

  fun reveal(action: View, progress: Float) {
    val outline = action.outlineProvider as Capsule
    outline.progress = progress
    action.invalidateOutline()
    action.isInvisible = 0f >= progress
    action.alpha = (progress * 2f).coerceIn(0f, 1f)
  }

  // Reserve space for the overshoot on the leading side. No text scaling or remeasurement per frame.
  private class Capsule : ViewOutlineProvider() {
    var progress = 0f

    override fun getOutline(view: View, outline: Outline) {
      val width = ((view.width - extra) * progress).roundToInt().coerceIn(0, view.width)
      val left = if (View.LAYOUT_DIRECTION_RTL == view.layoutDirection) { 0 } else { view.width - width }
      outline.setRoundRect(left, 0, left + width, view.height, minOf(width, view.height) / 2f)
    }

    companion object {
      val extra get() = 8.dpi
    }
  }
}
