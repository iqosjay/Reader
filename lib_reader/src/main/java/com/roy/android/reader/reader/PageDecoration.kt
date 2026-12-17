package com.roy.android.reader.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import java.util.Calendar
import kotlin.math.max

internal class PageDecoration(private val context: Context) {
  private val dp = context.resources.displayMetrics.density
  private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    this.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, context.resources.displayMetrics)
  }
  private val battery = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.strokeWidth = dp
  }
  private val baseline = -(text.ascent() + text.descent()) / 2f
  private val lineHeight = text.descent() - text.ascent()
  val margin = max(32f * dp, lineHeight + 16f * dp)
  val halfGutter = 12f * dp
  // The crease darkens the existing grain. The two soft highlights keep it visible on black paper too.
  private val spine by lazy(LazyThreadSafetyMode.NONE) {
    Paint(Paint.DITHER_FLAG).apply {
      this.shader = LinearGradient(
        0f, 0f, halfGutter, 0f,
        intArrayOf(0x64000000, 0x42000000, 0x2b000000, 0x14000000, 0, 0x00ffffff, 0x14ffffff, 0x00ffffff),
        floatArrayOf(0f, .04f, .11f, .26f, .49f, .5f, .67f, 1f),
        Shader.TileMode.MIRROR
      )
    }
  }
  private var heading = ""
  private var progress = context.getString(R.string.reader_progress, 0f)
  private var time = ""

  fun updateHeading(title: String, available: Float, ink: Int, eink: Boolean) {
    text.let {
      it.color = ink
      it.alpha = if (eink) 255 else 208
    }
    battery.let {
      it.color = ink
      it.alpha = text.alpha
    }
    heading = TextUtils.ellipsize(title.spacedChapterTitle(), text, available, TextUtils.TruncateAt.END).toString()
  }

  fun updateProgress(percent: Float) {
    progress = context.getString(R.string.reader_progress, percent)
  }

  fun updateTime() {
    val now = Calendar.getInstance()
    time = context.getString(R.string.reader_clock, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
  }

  fun drawSpine(canvas: Canvas, center: Float, height: Float) {
    canvas.save()
    canvas.translate(center, 0f)
    canvas.drawRect(-halfGutter, 0f, halfGutter, height, spine)
    canvas.restore()
  }

  fun draw(canvas: Canvas, left: Float, right: Float, top: Float, bottom: Float, viewport: Rect, charge: Int) {
    if (lineHeight <= top - viewport.top) {
      canvas.drawText(heading, left, (viewport.top + top) / 2 + baseline, text)
    }
    if (lineHeight > viewport.bottom - bottom) {
      return
    }
    val center = (viewport.bottom + bottom) / 2f
    val y = center + baseline
    val progressEnd = left + text.measureText(progress)
    if (progressEnd <= right) {
      canvas.drawText(progress, left, y, text)
    }
    val clockLeft = right - text.measureText(time)
    if (progressEnd + 8 * dp > clockLeft) {
      return
    }
    canvas.drawText(time, clockLeft, y, text)
    if (0 <= charge && progressEnd + 40 * dp <= clockLeft) {
      drawBattery(canvas, clockLeft - 10 * dp, center, charge)
    }
  }

  private fun drawBattery(canvas: Canvas, right: Float, center: Float, charge: Int) {
    val left = right - 20 * dp
    battery.style = Paint.Style.STROKE
    canvas.drawRoundRect(left, center - 5 * dp, right, center + 5 * dp, 2 * dp, 2 * dp, battery)
    battery.style = Paint.Style.FILL
    canvas.drawRect(right + dp, center - 2 * dp, right + 2 * dp, center + 2 * dp, battery)
    val fill = 16 * dp * charge / 100f
    canvas.drawRect(left + 2 * dp, center - 3 * dp, left + 2 * dp + fill, center + 3 * dp, battery)
  }
}
