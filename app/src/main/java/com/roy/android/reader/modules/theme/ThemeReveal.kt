package com.roy.android.reader.modules.theme

import android.animation.Animator
import android.animation.ObjectAnimator
import android.graphics.Point
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.animation.doOnEnd
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import kotlin.math.hypot
import kotlin.math.max

internal fun revealRadius(width: Int, height: Int, x: Int, y: Int): Float =
  hypot(max(x, width - x).toDouble(), max(y, height - y).toDouble()).toFloat() + 1f

internal class ThemeReveal(private val page: ViewGroup) {
  private var layer: View? = null
  private var animator: Animator? = null
  val active get() = null != layer

  fun start(@ColorInt color: Int, origin: Point, animated: Boolean, applyTheme: () -> Unit) {
    if (active) {
      return
    }
    val width = page.width
    val height = page.height
    if (!animated || !page.isAttachedToWindow || !page.isHardwareAccelerated || 0 >= width || 0 >= height) {
      applyTheme()
      return
    }

    // Leave the old palette in place until the overlay covers even the farthest corner.
    val cover = View(page.context).apply {
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      setBackgroundColor(color)
      layout(0, 0, width, height)
    }
    layer = cover
    page.overlay.add(cover)
    val x = origin.x.coerceIn(0, width)
    val y = origin.y.coerceIn(0, height)
    val reveal = ViewAnimationUtils.createCircularReveal(cover, x, y, 0f, revealRadius(width, height, x, y))
    animator = reveal
    reveal.duration = 360L
    reveal.interpolator = FastOutSlowInInterpolator()
    reveal.doOnEnd {
      if (animator !== reveal) {
        return@doOnEnd
      }
      applyTheme()
      if (layer === cover) {
        fadeOut(cover)
      }
    }
    reveal.start()
  }

  private fun fadeOut(cover: View) {
    val fade = ObjectAnimator.ofFloat(cover, View.ALPHA, 1f, 0f)
    animator = fade
    fade.duration = 120L
    fade.doOnEnd {
      if (animator === fade) {
        animator = null
        removeLayer()
      }
    }
    fade.start()
  }

  fun cancel() {
    // Cancelling an Animator also dispatches onAnimationEnd.
    val running = animator
    animator = null
    running?.cancel()
    removeLayer()
  }

  private fun removeLayer() {
    layer?.let { page.overlay.remove(it) }
    layer = null
  }
}
