package com.roy.android.reader.modules.theme

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.Shape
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
import androidx.core.graphics.withScale
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.util.ViewUtils.revealTint
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

internal fun revealRadius(width: Int, height: Int, x: Int, y: Int): Float =
  hypot(max(x, width - x).toDouble(), max(y, height - y).toDouble()).toFloat() + 1f

internal class OutgoingTheme(val content: FrameLayout, val backgroundColor: Int)

internal class ThemePreviewLayer(
  val content: FrameLayout,
  val waveColor: Int,
  val check: View? = null,
  val backgroundColor: Int = Color.TRANSPARENT,
  val reverseFrom: OutgoingTheme? = null,
  val onFrame: ((Float) -> Unit)? = null
)

// Both the tap and the grid coordinates are physical pixels, including in RTL layouts.
internal fun previewBounds(left: Int, top: Int, width: Int, height: Int) =
  FrameLayout.LayoutParams(width, height, Gravity.TOP or Gravity.LEFT).apply {
    this.leftMargin = left
    this.topMargin = top
  }

private const val EXPAND_MS = 420L
private const val LEAD_MS = 56L

internal fun themeEasing(reverse: Boolean): TimeInterpolator {
  val easing = FastOutSlowInInterpolator()
  return if (reverse) { TimeInterpolator { 1f - easing.getInterpolation(1f - it) } } else { easing }
}

internal class ThemeWave(private val x: Float, private val y: Float, private val radius: Float, color: Int) : Shape() {
  private val easing = FastOutSlowInInterpolator()
  private var outer = 0f
  private var inner = 0f
  private val gradient = RadialGradient(
    x, y, radius, intArrayOf(revealTint(color), revealTint(color), ColorUtils.setAlphaComponent(color, 0)),
    floatArrayOf(0f, .78f, 1f), Shader.TileMode.CLAMP
  )

  fun advance(elapsed: Float) {
    outer = easing.getInterpolation((elapsed / EXPAND_MS).coerceIn(0f, 1f))
    inner = easing.getInterpolation(((elapsed - LEAD_MS) / EXPAND_MS).coerceIn(0f, 1f))
  }

  override fun draw(canvas: Canvas, paint: Paint) {
    if (outer <= inner) {
      return
    }
    // The transparent grid must show through behind the reveal. Scale one shader with the leading edge.
    val thickness = radius * (1f - inner / outer)
    paint.let {
      it.shader = gradient
      it.style = Paint.Style.STROKE
      it.strokeWidth = thickness
    }
    canvas.withScale(outer, outer, x, y) {
      drawCircle(x, y, radius - thickness / 2f, paint)
    }
  }
}

internal class ThemeReveal(
  private val page: ViewGroup,
  private val background: FrameLayout? = null,
  private val onCancel: () -> Unit = {}
) {
  private var layer: FrameLayout? = null
  private var animator: Animator? = null
  private var cleanup: OneShotPreDrawListener? = null
  private var tapped: View? = null
  val active get() = null != layer

  fun start(origin: Point, animated: Boolean, swatch: View?, preview: () -> ThemePreviewLayer, applyTheme: () -> Unit) {
    if (active) {
      return
    }
    val w = page.width
    val h = page.height
    if (!animated || !page.isAttachedToWindow || !page.isHardwareAccelerated || 0 >= w || 0 >= h) {
      applyTheme()
      return
    }

    val target = preview()
    val x = origin.x.coerceIn(0, w)
    val y = origin.y.coerceIn(0, h)
    val radius = ceil(revealRadius(w, h, x, y))
    val wave = ThemeWave(x.toFloat(), y.toFloat(), radius, target.waveColor)
    val waveDrawable = ShapeDrawable(wave)
    val source = target.reverseFrom
    val reverse = null != source
    val cover = source?.content ?: target.content
    val overlay = FrameLayout(page.context).apply {
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      if (reverse) {
        // Keep the destination exposed outside the shrinking circle, without touching live rows.
        target.content.foreground = waveDrawable
        this.addView(target.content, w, h)
      } else {
        this.background = waveDrawable
        cover.visibility = View.INVISIBLE
      }
      this.addView(cover, w, h)
      this.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
      this.layout(0, 0, w, h)
    }
    layer = overlay
    tapped = swatch
    page.overlay.add(overlay)

    val waveMotion = ValueAnimator.ofFloat(0f, 1f).apply {
      this.duration = EXPAND_MS + LEAD_MS
      this.interpolator = LinearInterpolator()
      this.addUpdateListener {
        val progress = if (reverse) { 1f - it.animatedFraction } else { it.animatedFraction }
        wave.advance(progress * it.duration)
        target.onFrame?.invoke(it.animatedFraction * it.duration)
        waveDrawable.invalidateSelf()
      }
    }
    val startRadius = if (reverse) { radius } else { 0f }
    val endRadius = if (reverse) { 0f } else { radius }
    val easing = themeEasing(reverse)
    fun circle(view: View, centerX: Int, centerY: Int) =
      ViewAnimationUtils.createCircularReveal(view, centerX, centerY, startRadius, endRadius).apply {
        this.duration = EXPAND_MS
        this.interpolator = easing
        this.doOnStart { view.visibility = View.VISIBLE }
        if (reverse) {
          // Android removes the clip at the end. The wave still has its final 56 ms to travel.
          this.doOnEnd { view.visibility = View.INVISIBLE }
        }
      }

    // Both clips follow the same physical circle. The lower one sits under the real grid and bar shadow.
    val motion = AnimatorSet().apply {
      val delay = if (reverse) { 0L } else { LEAD_MS }
      this.play(waveMotion)
      this.play(circle(cover, x, y)).after(delay)
      background?.let { below ->
        val point = IntArray(2)
        page.getLocationInWindow(point)
        val windowX = point[0] + x
        val windowY = point[1] + y
        below.getLocationInWindow(point)
        below.setBackgroundColor(target.backgroundColor)
        val paper = if (null != source) {
          val old = View(below.context).apply {
            this.setBackgroundColor(source.backgroundColor)
            this.layout(0, 0, below.width, below.height)
          }
          below.overlay.add(old)
          below.visibility = View.VISIBLE
          old
        } else {
          below
        }
        this.play(circle(paper, windowX - point[0], windowY - point[1])).after(delay)
      }
      if (null != swatch) {
        val bounce = ValueAnimator.ofFloat(1f, .90f, 1.05f, 1f).apply {
          this.duration = 240L
          this.interpolator = LinearInterpolator()
          this.addUpdateListener {
            val scale = it.animatedValue as Float
            swatch.scaleTo(scale)
            target.check?.scaleTo(scale)
          }
        }
        this.play(bounce).with(waveMotion)
      }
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

  private fun View.scaleTo(scale: Float) {
    scaleX = scale
    scaleY = scale
  }

  fun cancel() {
    // Cancelling an Animator also dispatches onAnimationEnd.
    val running = animator
    animator = null
    if (null != running) {
      running.cancel()
      onCancel()
    }
    removeLayer()
  }

  private fun removeLayer() {
    cleanup?.removeListener()
    cleanup = null
    tapped?.scaleTo(1f)
    tapped = null
    background?.let {
      it.visibility = View.INVISIBLE
      it.overlay.clear()
    }
    layer?.let { page.overlay.remove(it) }
    layer = null
  }
}
