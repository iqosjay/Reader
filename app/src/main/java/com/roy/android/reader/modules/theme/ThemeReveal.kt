package com.roy.android.reader.modules.theme

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ShapeDrawable
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.core.animation.doOnEnd
import androidx.core.animation.doOnStart
import androidx.core.graphics.ColorUtils
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.util.ViewUtils.revealTint
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

internal fun revealRadius(width: Int, height: Int, x: Int, y: Int): Float =
  hypot(max(x, width - x).toDouble(), max(y, height - y).toDouble()).toFloat() + 1f

internal class ThemeSnapshot(val image: Bitmap, val waveColor: Int, val swatch: View? = null)

internal class ThemeReveal(private val page: ViewGroup) {
  private var layer: FrameLayout? = null
  private var animator: Animator? = null
  private var cleanup: OneShotPreDrawListener? = null
  private var tapped: View? = null
  val active get() = null != layer

  fun start(origin: Point, animated: Boolean, swatch: View, preview: () -> ThemeSnapshot, applyTheme: () -> Unit) {
    if (active) {
      return
    }
    val w = page.width
    val h = page.height
    if (!animated || !page.isAttachedToWindow || !page.isHardwareAccelerated || 0 >= w || 0 >= h) {
      applyTheme()
      return
    }

    val snapshot = try {
      preview()
    } catch (x: Throwable) {
      if (x !is OutOfMemoryError) {
        throw x
      }
      // A large window can exhaust the bitmap budget. The selection still works.
      applyTheme()
      return
    }
    val x = origin.x.coerceIn(0, w)
    val y = origin.y.coerceIn(0, h)
    val radius = ceil(revealRadius(w, h, x, y)).toInt()
    val wave = colorWave(snapshot.waveColor, radius)
    val cover = FrameLayout(page.context).apply {
      this.background = BitmapDrawable(this.resources, snapshot.image)
      // The delayed platform reveal does not clip its target during the delay.
      this.visibility = View.INVISIBLE
      snapshot.swatch?.let { addSwatch(this, swatch, it) }
    }
    val overlay = FrameLayout(page.context).apply {
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      this.addView(wave, bounds(x - radius, y - radius, radius * 2, radius * 2))
      this.addView(cover, w, h)
      this.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
      this.layout(0, 0, w, h)
    }
    layer = overlay
    tapped = swatch
    page.overlay.add(overlay)

    val easing = FastOutSlowInInterpolator()
    val expand = ValueAnimator.ofFloat(0f, 1f).apply {
      this.duration = EXPAND_MS
      this.interpolator = easing
      this.addUpdateListener { wave.scaleTo(it.animatedFraction) }
    }
    val bounce = ValueAnimator.ofFloat(1f, .90f, 1.05f, 1f).apply {
      this.duration = 240L
      this.interpolator = LinearInterpolator()
      this.addUpdateListener {
        val scale = it.animatedValue as Float
        swatch.scaleTo(scale)
        snapshot.swatch?.scaleTo(scale)
      }
    }
    val reveal = ViewAnimationUtils.createCircularReveal(cover, x, y, 0f, radius.toFloat()).apply {
      this.duration = EXPAND_MS
      this.interpolator = easing
      this.doOnStart { cover.visibility = View.VISIBLE }
    }
    val motion = AnimatorSet().apply {
      this.playTogether(expand, bounce)
      this.play(reveal).after(LEAD_MS)
    }
    animator = motion
    motion.let { animation ->
      animation.doOnEnd {
        if (animator !== animation) {
          return@doOnEnd
        }
        animator = null
        applyTheme()
        if (layer === overlay) {
          // Keep the final frame until the real bar and grid have been laid out.
          cleanup = page.doOnPreDraw { removeLayer() }
          page.invalidate()
        }
      }
      animation.start()
    }
  }

  private fun colorWave(color: Int, radius: Int): View {
    val r = radius.toFloat()
    val tint = revealTint(color)
    val gradient = RadialGradient(
      r, r, r, intArrayOf(tint, tint, ColorUtils.setAlphaComponent(color, 0)),
      floatArrayOf(0f, .78f, 1f), Shader.TileMode.CLAMP
    )
    // Scale one shader around the tap, without allocating another screen-sized bitmap.
    return View(page.context).apply {
      this.background = ShapeDrawable().also { it.paint.shader = gradient }
      this.scaleTo(0f)
    }
  }

  private fun addSwatch(cover: FrameLayout, source: View, target: View) {
    val list = source.parent as ViewGroup
    val start = IntArray(2)
    val position = IntArray(2)
    page.getLocationInWindow(start)
    list.getLocationInWindow(position)
    // Mirror the viewport so a partially scrolled row cannot bounce over the toolbar.
    val viewport = FrameLayout(page.context)
    viewport.addView(target, bounds(source.left, source.top, source.width, source.height))
    cover.addView(viewport, bounds(position[0] - start[0], position[1] - start[1], list.width, list.height))
  }

  private fun bounds(x: Int, y: Int, w: Int, h: Int) = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.LEFT).apply {
    this.leftMargin = x
    this.topMargin = y
  }

  private fun View.scaleTo(scale: Float) {
    scaleX = scale
    scaleY = scale
  }

  fun cancel() {
    // Cancelling an Animator also dispatches onAnimationEnd.
    val running = animator
    animator = null
    running?.cancel()
    removeLayer()
  }

  private fun removeLayer() {
    cleanup?.removeListener()
    cleanup = null
    tapped?.scaleTo(1f)
    tapped = null
    layer?.let { page.overlay.remove(it) }
    layer = null
  }

  private companion object {
    const val EXPAND_MS = 420L
    const val LEAD_MS = 56L
  }
}
