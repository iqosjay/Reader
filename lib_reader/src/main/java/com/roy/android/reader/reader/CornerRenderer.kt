package com.roy.android.reader.reader

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.min

internal class CornerRenderer(private val density: Float) {
  private val rim = Path()
  private val exposed = Path()
  private val back = Path()
  private val matrix = Matrix()
  private val values = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val shadow = LinearGradient(0f, 0f, 1f, 0f, 0x59000000, 0, Shader.TileMode.CLAMP)
  private val coverShadow = LinearGradient(
    0f, 0f, 1f, 0f,
    intArrayOf(0x80000000.toInt(), 0x3d000000, 0x12000000, 0),
    floatArrayOf(0f, .16f, .58f, 1f),
    Shader.TileMode.CLAMP
  )
  private val roll = LinearGradient(
    0f, 0f, 1f, 0f,
    intArrayOf(0x4d000000, 0x34000000, 0x16000000, 0x00000000),
    floatArrayOf(0f, .24f, .58f, 1f),
    Shader.TileMode.CLAMP
  )

  private fun paths(fold: CornerFold) {
    val ox = fold.originX
    val oy = fold.originY
    val tx = fold.tipX
    val ty = fold.tipY
    rim.rewind()
    back.rewind()
    if (.5f > fold.lift) {
      rim.moveTo(tx, oy)
      rim.lineTo(tx, fold.farY)
      back.addRect(min(tx, fold.creaseX), 0f, maxOf(tx, fold.creaseX), fold.height, Path.Direction.CW)
    } else {
      // Each sheet edge is tangent to a quadratic arc. Split both arcs at their
      // midpoints so the reverse side shares the curved outline without seams.
      val edgeX = fold.startX
      val tangentX = ox + 1.5f * (edgeX - ox)
      val joinX = (edgeX + tx) * .5f
      val joinY = (oy + ty) * .5f
      rim.moveTo(tangentX, oy)
      rim.quadTo(edgeX, oy, joinX, joinY)
      rim.lineTo(tx, ty)
      back.moveTo(fold.creaseX, fold.creaseY)
      back.quadTo((edgeX + joinX) * .5f, (oy + joinY) * .5f, joinX, joinY)
      back.lineTo(tx, ty)

      val side = fold.sideControl
      if (side + fold.lift > 2f * fold.height) {
        // For near-horizontal folds the other arc is offscreen. Intersect the
        // straight parts with the viewport before sending their coordinates to Canvas.
        val edgeAtBottom = tx + (ox - tx) * (fold.height - fold.lift) / (side - fold.lift)
        val creaseAtBottom = fold.creaseX - (fold.farY - fold.creaseY) * fold.normalY / fold.normalX
        rim.lineTo(edgeAtBottom, fold.farY)
        back.lineTo(edgeAtBottom, fold.farY)
        back.lineTo(creaseAtBottom, fold.farY)
      } else {
        val sideY = if (fold.corner.bottom) oy - side else side
        val bendX = (ox + tx) * .5f
        val bendY = (sideY + ty) * .5f
        val finishX = ox + (tx - ox) * .125f
        val finishY = sideY + (ty - oy) * .125f
        rim.lineTo(bendX, bendY)
        rim.quadTo(ox, sideY, ox, oy + 1.5f * (sideY - oy))
        back.lineTo(bendX, bendY)
        back.quadTo((bendX + ox) * .5f, (bendY + sideY) * .5f, finishX, finishY)
      }
      back.close()
    }
    exposed.set(rim)
    exposed.lineTo(ox, fold.farY)
    exposed.lineTo(ox, oy)
    exposed.close()
  }

  private fun reflection(fold: CornerFold): Matrix {
    val nx = fold.normalX
    val ny = fold.normalY
    values[0] = 1f - 2f * nx * nx
    values[1] = -2f * nx * ny
    values[2] = fold.reflectX(0f, 0f)
    values[3] = values[1]
    values[4] = 1f - 2f * ny * ny
    values[5] = fold.reflectY(0f, 0f)
    matrix.setValues(values)
    return matrix
  }

  private fun gradient(shader: LinearGradient, x: Float, y: Float, dx: Float, dy: Float) {
    values[0] = dx
    values[1] = -dy
    values[2] = x
    values[3] = dy
    values[4] = dx
    values[5] = y
    matrix.setValues(values)
    shader.setLocalMatrix(matrix)
    paint.shader = shader
  }

  fun cover(canvas: Canvas, edge: Float, height: Float) {
    val span = density * 12f
    gradient(coverShadow, edge, 0f, span, 0f)
    canvas.drawRect(edge, 0f, edge + span, height, paint)
    paint.shader = null
  }

  private fun edgeShadow(canvas: Canvas, radius: Float) {
    paint.style = Paint.Style.STROKE
    paint.strokeJoin = Paint.Join.ROUND
    paint.color = 0x12000000
    paint.strokeWidth = min(12f * density, radius * .5f)
    canvas.drawPath(rim, paint)
    paint.color = 0x26000000
    paint.strokeWidth *= .46f
    canvas.drawPath(rim, paint)
    paint.color = 0x4a000000
    paint.strokeWidth *= .4f
    canvas.drawPath(rim, paint)
    paint.style = Paint.Style.FILL
    paint.alpha = 255
  }

  inline fun draw(canvas: Canvas, fold: CornerFold, paper: Int, drawPage: (Int) -> Unit) {
    if (.4f > fold.distance) {
      return
    }
    val remaining = 2f * fold.width - fold.reach
    if (.4f > remaining) {
      drawPage(fold.corner.direction)
      return
    }
    val radius = min(28f * density, min(fold.distance * .25f, remaining * .5f))
    val dx = fold.normalX * radius
    val dy = fold.normalY * radius
    paths(fold)
    edgeShadow(canvas, radius)
    canvas.save()
    canvas.clipPath(exposed)
    drawPage(fold.corner.direction)
    gradient(shadow, fold.creaseX, fold.creaseY, -dx, -dy)
    canvas.drawPath(exposed, paint)
    canvas.restore()

    canvas.save()
    canvas.clipPath(back)
    canvas.save()
    canvas.concat(reflection(fold))
    drawPage(0)
    canvas.restore()
    canvas.drawColor((paper and 0x00ffffff) or 0xce000000.toInt())
    canvas.drawColor(0x14000000)
    gradient(roll, fold.creaseX, fold.creaseY, dx, dy)
    canvas.drawPath(back, paint)
    paint.shader = null
    canvas.restore()
  }
}
