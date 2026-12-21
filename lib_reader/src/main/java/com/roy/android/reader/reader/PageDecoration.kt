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
import com.roy.android.reader.common.util.Dimensions.dpf
import java.util.Calendar
import kotlin.math.max

internal class PageDecoration(private val context: Context) {
  private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    this.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, context.resources.displayMetrics)
  }
  private val batteryStroke = 1.dpf
  private val battery = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.strokeWidth = batteryStroke
  }
  private val clockGap = 8.dpf
  private val batterySpace = 40.dpf
  private val batteryGap = 10.dpf
  private val batteryWidth = 20.dpf
  private val batteryHalfHeight = 5.dpf
  private val batteryRadius = 2.dpf
  private val fillWidth = 16.dpf
  private val fillHalfHeight = 3.dpf
  private val baseline = -(text.ascent() + text.descent()) / 2f
  private val lineHeight = text.descent() - text.ascent()
  val margin = max(32.dpf, lineHeight + 16.dpf)
  val halfGutter = 12.dpf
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
      it.alpha = if (eink) { 255 } else { 208 }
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
    canvas.let {
      it.save()
      it.translate(center, 0f)
      it.drawRect(-halfGutter, 0f, halfGutter, height, spine)
      it.restore()
    }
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
    if (progressEnd + clockGap > clockLeft) {
      return
    }
    canvas.drawText(time, clockLeft, y, text)
    if (0 <= charge && progressEnd + batterySpace <= clockLeft) {
      drawBattery(canvas, clockLeft - batteryGap, center, charge)
    }
  }

  private fun drawBattery(canvas: Canvas, right: Float, center: Float, charge: Int) {
    val left = right - batteryWidth
    battery.style = Paint.Style.STROKE
    canvas.drawRoundRect(left, center - batteryHalfHeight, right, center + batteryHalfHeight, batteryRadius, batteryRadius, battery)
    battery.style = Paint.Style.FILL
    canvas.drawRect(right + batteryStroke, center - batteryRadius, right + batteryRadius, center + batteryRadius, battery)
    val fill = fillWidth * charge / 100f
    canvas.drawRect(left + batteryRadius, center - fillHalfHeight, left + batteryRadius + fill, center + fillHalfHeight, battery)
  }
}
