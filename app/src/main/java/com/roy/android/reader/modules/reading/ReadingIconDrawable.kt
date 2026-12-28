package com.roy.android.reader.modules.reading

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withSave
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.util.Dimensions.dpi
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong

internal abstract class ReadingIconDrawable : Drawable() {
  private val size = 24.dpi
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.strokeCap = Paint.Cap.ROUND
    this.strokeJoin = Paint.Join.ROUND
  }
  private var motion: ValueAnimator? = null
  private var target = 0f
  private var fraction = 0f
    set(value) {
      if (field != value) {
        field = value
        invalidateSelf()
      }
    }

  fun setActive(active: Boolean, animate: Boolean) {
    val end = if (active) { 1f } else { 0f }
    if (end == target && animate) {
      return
    }
    target = end
    cancelMotion()
    if (!animate || !isVisible || fraction == end) {
      fraction = end
      return
    }
    // A reversal continues from the visible shape instead of restarting at an endpoint.
    val animator = ValueAnimator.ofFloat(fraction, end)
    motion = animator
    animator.run {
      duration = (280L * abs(end - fraction)).roundToLong().coerceAtLeast(1L)
      interpolator = FastOutSlowInInterpolator()
      addUpdateListener { fraction = it.animatedValue as Float }
      doOnEnd {
        if (motion === animator) {
          motion = null
          fraction = end
        }
      }
      start()
    }
  }

  private fun cancelMotion() {
    val previous = motion
    motion = null
    previous?.cancel()
  }

  override fun jumpToCurrentState() {
    cancelMotion()
    fraction = target
  }

  override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
    if (!visible) {
      jumpToCurrentState()
    }
    return super.setVisible(visible, restart)
  }

  override fun draw(canvas: Canvas) {
    val area = bounds
    if (area.isEmpty) {
      return
    }
    val unit = minOf(area.width(), area.height()) / 24f
    canvas.withSave {
      translate(area.exactCenterX(), area.exactCenterY())
      scale(unit, unit)
      drawIcon(this, paint, fraction)
    }
  }

  protected abstract fun drawIcon(canvas: Canvas, paint: Paint, fraction: Float)

  override fun getIntrinsicWidth() = size
  override fun getIntrinsicHeight() = size
  override fun getAlpha() = paint.alpha

  override fun setAlpha(alpha: Int) {
    paint.alpha = alpha.coerceIn(0, 255)
    invalidateSelf()
  }

  override fun getColorFilter(): ColorFilter? = paint.colorFilter

  override fun setColorFilter(colorFilter: ColorFilter?) {
    paint.colorFilter = colorFilter
    invalidateSelf()
  }

  @Suppress("OVERRIDE_DEPRECATION")
  override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class DayNightDrawable : ReadingIconDrawable() {
  private val crescent = Path()

  override fun drawIcon(canvas: Canvas, paint: Paint, fraction: Float) {
    val moon = 1f - fraction
    val radius = 5f + 4.5f * moon
    canvas.rotate(-45f)
    paint.style = Paint.Style.FILL
    if (0f == moon) {
      canvas.drawCircle(0f, 0f, radius, paint)
    } else {
      // Equal-radius arcs leave a transparent cutout even over textured paper.
      val angle = 58f * moon
      val offset = 2f * radius * cos(Math.toRadians(angle.toDouble())).toFloat()
      crescent.run {
        rewind()
        arcTo(-radius, -radius, radius, radius, angle, 360f - 2f * angle, true)
        arcTo(offset - radius, -radius, offset + radius, radius, 180f + angle, -2f * angle, false)
        close()
      }
      canvas.drawPath(crescent, paint)
    }
    val rays = (1f - 2f * moon).coerceAtLeast(0f)
    if (0f < rays) {
      paint.let {
        it.style = Paint.Style.STROKE
        it.strokeWidth = 2f * rays
      }
      canvas.rotate(45f * rays)
      val inner = radius + 3f * rays
      repeat(8) {
        canvas.drawLine(inner, 0f, inner + 2f * rays, 0f, paint)
        canvas.rotate(45f)
      }
    }
  }
}

internal class BookmarkDrawable : ReadingIconDrawable() {
  private val ribbon = Path().apply {
    this.moveTo(-6f, 8f)
    this.lineTo(-6f, -7f)
    this.quadTo(-6f, -8f, -5f, -8f)
    this.lineTo(5f, -8f)
    this.quadTo(6f, -8f, 6f, -7f)
    this.lineTo(6f, 8f)
    this.lineTo(0f, 5f)
    this.close()
  }

  override fun drawIcon(canvas: Canvas, paint: Paint, fraction: Float) {
    paint.let {
      it.style = Paint.Style.STROKE
      it.strokeWidth = 2f
    }
    canvas.drawPath(ribbon, paint)
    if (0f < fraction) {
      // Keep the outline fixed while the fill travels down the ribbon.
      canvas.clipRect(-6f, -8f, 6f, -8f + 16f * fraction)
      paint.style = Paint.Style.FILL
      canvas.drawPath(ribbon, paint)
    }
  }
}
