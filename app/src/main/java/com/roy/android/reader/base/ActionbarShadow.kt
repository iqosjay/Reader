package com.roy.android.reader.base

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View

// Bitmap captures used by theme reveals and book covers omit native elevation shadows.
internal fun Canvas.drawActionbarShadow(slot: View) {
  if (isHardwareAccelerated || !slot.isShown || null == slot.outlineProvider || 0f >= slot.elevation) {
    return
  }
  val top = slot.bottom.toFloat()
  val bottom = top + 2f * slot.elevation
  val shade = Paint().apply {
    this.shader = LinearGradient(
      0f, top, 0f, bottom, intArrayOf(0x25000000, 0x12000000, 0x07000000, 0),
      floatArrayOf(0f, .25f, .55f, 1f), Shader.TileMode.CLAMP
    )
  }
  drawRect(slot.left.toFloat(), top, slot.right.toFloat(), bottom, shade)
}
