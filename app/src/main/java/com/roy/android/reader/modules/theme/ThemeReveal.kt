package com.roy.android.reader.modules.theme

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.Shape
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.theme.Palette
import kotlin.math.hypot
import kotlin.math.max

private const val EXPAND_MS = 420L
private const val LEAD_MS = 56L

internal fun revealRadius(width: Int, height: Int, x: Float, y: Float) = hypot(max(x, width - x), max(y, height - y)) + 1f

// Reveal the already mounted destination. No window or view swap occurs on the last frame.
internal class ThemeReveal(private val stage: View) {
  private var overlay: ShapeDrawable? = null
  private var prepared: OutgoingFrame? = null
  private var animation: ValueAnimator? = null
  private var pending: OneShotPreDrawListener? = null

  val waiting get() = null != prepared

  fun start(source: View, previous: Palette, colors: Palette, applyTheme: () -> Unit) {
    cancel()
    capture(source, colors.action, previous.dark && !colors.dark)
    applyTheme()
    play()
  }

  // The reader may need to lay out text and decode its paper before the reveal can start.
  fun capture(source: View, tint: Int, retract: Boolean) {
    val width = stage.width
    val height = stage.height
    if (!stage.isHardwareAccelerated || 0 >= width || 0 >= height) {
      cancel()
      return
    }
    val origin = IntArray(2)
    val offset = IntArray(2)
    source.getLocationInWindow(origin)
    stage.getLocationInWindow(offset)
    val x = (origin[0] - offset[0] + source.width / 2f).coerceIn(0f, width.toFloat())
    val y = (origin[1] - offset[1] + source.height / 2f).coerceIn(0f, height.toFloat())
    val modes = source.parent as? ModeButtons
    val checks: ModeButtons.Checks?
    val snapshot = try {
      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      checks = if (null == modes) {
        stage.draw(canvas)
        null
      } else {
        modes.capture(stage) { stage.draw(canvas) }
      }
      bitmap
    } catch (x: Throwable) {
      // A hardware-only bitmap or memory pressure should never prevent changing themes.
      if (x !is IllegalArgumentException && x !is IllegalStateException && x !is OutOfMemoryError) {
        throw x
      }
      return
    } finally {
      // A second night-mode tap captures the composite frame before removing the first reveal.
      cancel()
    }
    val frame = OutgoingFrame(snapshot, x, y, tint, retract).also {
      it.checks = checks
    }
    val cover = ShapeDrawable(frame).apply {
      this.setBounds(0, 0, width, height)
    }
    stage.overlay.add(cover)
    overlay = cover
    prepared = frame
  }

  fun play(onReveal: (() -> Unit)? = null) {
    val frame = prepared ?: return
    val cover = overlay ?: return
    prepared = null
    pending = stage.doOnPreDraw {
      pending = null
      frame.checks?.attach(stage)
      var revealAction = onReveal
      val motion = ValueAnimator.ofFloat(0f, (EXPAND_MS + LEAD_MS).toFloat())
      animation = motion
      motion.run {
        duration = EXPAND_MS + LEAD_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
          frame.elapsed = it.animatedValue as Float
          if (frame.sourceRevealMs <= frame.elapsed) {
            revealAction?.invoke()
            revealAction = null
          }
          cover.invalidateSelf()
        }
        doOnEnd {
          if (motion === animation) {
            animation = null
            pending = stage.doOnPreDraw { this@ThemeReveal.cancel() }
            stage.invalidate()
          }
        }
        start()
      }
    }
    stage.invalidate()
  }

  fun cancel() {
    prepared = null
    pending?.removeListener()
    pending = null
    val running = animation
    animation = null
    running?.cancel()
    overlay?.let { stage.overlay.remove(it) }
    overlay = null
  }
}

private class OutgoingFrame(
  private val snapshot: Bitmap,
  private val x: Float,
  private val y: Float,
  color: Int,
  private val retract: Boolean
) : Shape() {
  // A shrinking snapshot covers the button until the inner circle closes.
  val sourceRevealMs = if (retract) { EXPAND_MS } else { LEAD_MS }
  var elapsed = 0f
  var checks: ModeButtons.Checks? = null
  private val easing = FastOutSlowInInterpolator()
  private val cutout = Path()
  private val radius = revealRadius(snapshot.width, snapshot.height, x, y)
  private val tint = ColorUtils.setAlphaComponent(color, 51)
  private val gradient = RadialGradient(
    x, y, radius, intArrayOf(tint, tint, ColorUtils.setAlphaComponent(color, 0)),
    floatArrayOf(0f, .78f, 1f), Shader.TileMode.CLAMP
  )

  override fun draw(canvas: Canvas, paint: Paint) {
    // The dark layer always occupies the circle. On return, play the two edges backwards.
    val time = if (retract) { EXPAND_MS + LEAD_MS - elapsed } else { elapsed }
    val outer = easing.getInterpolation((time / EXPAND_MS).coerceIn(0f, 1f))
    val inner = easing.getInterpolation(((time - LEAD_MS) / EXPAND_MS).coerceIn(0f, 1f))
    if ((!retract && 1f <= inner) || (retract && 0f >= outer)) {
      return
    }
    cutout.run {
      rewind()
      fillType = Path.FillType.EVEN_ODD
      if (!retract) {
        addRect(0f, 0f, width, height, Path.Direction.CW)
      }
      addCircle(x, y, radius * inner, Path.Direction.CW)
    }
    canvas.withSave {
      clipPath(cutout)
      drawBitmap(snapshot, 0f, 0f, null)
      checks?.draw(this)
    }
    if (outer > inner) {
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
}
