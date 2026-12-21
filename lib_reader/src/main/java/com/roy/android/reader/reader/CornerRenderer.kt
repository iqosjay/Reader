package com.roy.android.reader.reader

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.roy.android.reader.common.util.Dimensions.dpf
import kotlin.math.min
import kotlin.math.sqrt

// Height of a lifted sheet, with no shadow at either resting position.
internal fun shadowDepth(progress: Float): Float {
  val fraction = progress.coerceIn(0f, 1f)
  return sqrt(4f * fraction * (1f - fraction))
}

internal class CornerRenderer {
  private val glintWidth = 1.dpf
  private val arcShadowLimit = 60.dpf
  private val coverShadowBase = 4.dpf
  private val coverShadowRange = 14.dpf
  private val foldRadiusBase = 10.dpf
  private val foldRadiusRange = 28.dpf
  private val exposed = Path()
  private val back = Path()
  private val matrix = Matrix()
  private val values = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
  // The two strips and quarter-circle meet edge to edge. AA would leave hairline seams.
  private val paint = Paint(Paint.DITHER_FLAG)
  private val shadowColors = intArrayOf(0x60000000, 0x46000000, 0x26000000, 0x10000000, 0x04000000, 0)
  private val stops = floatArrayOf(0f, .06f, .22f, .48f, .76f, 1f)
  private val cast = LinearGradient(0f, 0f, 1f, 0f, shadowColors, stops, Shader.TileMode.CLAMP)
  private val cross = LinearGradient(0f, 0f, 0f, 1f, shadowColors, stops, Shader.TileMode.CLAMP)
  private val tip = RadialGradient(0f, 0f, 1f, shadowColors, stops, Shader.TileMode.CLAMP)
  private val roll = LinearGradient(
    0f, 0f, 1f, 0f,
    intArrayOf(0x49000000, 0x20000000, 0, 0x00ffffff, 0x26ffffff, 0x00ffffff),
    floatArrayOf(0f, .10f, .27f, .28f, .47f, 1f),
    Shader.TileMode.CLAMP
  )

  private fun paths(fold: CornerFold) {
    val ox = fold.originX
    val oy = fold.originY
    val tx = fold.tipX
    val ty = fold.tipY
    exposed.rewind()
    back.rewind()
    if (.5f > fold.lift) {
      exposed.let {
        it.moveTo(tx, oy)
        it.lineTo(tx, fold.farY)
      }
      back.addRect(min(tx, fold.creaseX), 0f, maxOf(tx, fold.creaseX), fold.height, Path.Direction.CW)
    } else {
      // Each sheet edge is tangent to a quadratic arc. Split both arcs at their
      // midpoints so the reverse side shares the curved outline without seams.
      val edgeX = fold.startX
      val bend = fold.bend
      val tangentX = ox + (1f + bend) * (edgeX - ox)
      val joinX = edgeX + bend * (tx - edgeX)
      val joinY = oy + bend * (ty - oy)
      exposed.let {
        it.moveTo(tangentX, oy)
        it.quadTo(edgeX, oy, joinX, joinY)
        it.lineTo(tx, ty)
      }
      back.let {
        it.moveTo(fold.creaseX, fold.creaseY)
        it.quadTo((edgeX + joinX) * .5f, (oy + joinY) * .5f, joinX, joinY)
        it.lineTo(tx, ty)
      }

      val side = fold.sideControl
      if ((1f - bend) * side + bend * fold.lift > fold.height) {
        // For near-horizontal folds the other arc is offscreen. Intersect the
        // straight parts with the viewport before sending their coordinates to Canvas.
        val edgeAtBottom = tx + (ox - tx) * (fold.height - fold.lift) / (side - fold.lift)
        val creaseAtBottom = fold.creaseX - (fold.farY - fold.creaseY) * fold.normalY / fold.normalX
        exposed.lineTo(edgeAtBottom, fold.farY)
        back.let {
          it.lineTo(edgeAtBottom, fold.farY)
          it.lineTo(creaseAtBottom, fold.farY)
        }
      } else {
        val sideY = if (fold.corner.bottom) { oy - side } else { side }
        val bendX = ox + bend * (tx - ox)
        val bendY = sideY + bend * (ty - sideY)
        val finishX = ox + (tx - ox) * bend * .25f
        val finishY = sideY + (ty - oy) * bend * .25f
        exposed.let {
          it.lineTo(bendX, bendY)
          it.quadTo(ox, sideY, ox, oy + (1f + bend) * (sideY - oy))
        }
        back.let {
          it.lineTo(bendX, bendY)
          it.quadTo((bendX + ox) * .5f, (bendY + sideY) * .5f, finishX, finishY)
        }
      }
      back.close()
    }
    exposed.let {
      it.lineTo(ox, fold.farY)
      it.lineTo(ox, oy)
      it.close()
    }
  }

  private fun reflection(fold: CornerFold): Matrix {
    val nx = fold.normalX
    val ny = fold.normalY
    values.let {
      it[0] = 1f - 2f * nx * nx
      it[1] = -2f * nx * ny
      it[2] = fold.reflectX(0f, 0f)
      it[3] = it[1]
      it[4] = 1f - 2f * ny * ny
      it[5] = fold.reflectY(0f, 0f)
    }
    matrix.setValues(values)
    return matrix
  }

  private fun gradient(canvas: Canvas, shader: LinearGradient, x: Float, y: Float, dx: Float, dy: Float) {
    values.let {
      it[0] = dx
      it[1] = -dy
      it[2] = x
      it[3] = dy
      it[4] = dx
      it[5] = y
    }
    matrix.setValues(values)
    canvas.concat(matrix)
    paint.shader = shader
    canvas.drawPaint(paint)
  }

  fun cover(canvas: Canvas, edge: Float, width: Float, height: Float, strength: Float = 1f, arc: Boolean = false) {
    val depth = shadowDepth(edge / width) * strength
    if (0f >= depth) {
      return
    }
    val span = if (arc) {
      min(width * .13f, arcShadowLimit) * (.6f + .4f * depth)
    } else {
      coverShadowBase + coverShadowRange * depth
    }
    castEdge(canvas, edge, height, span, depth)
  }

  fun shadeSpread(canvas: Canvas, arc: SpreadArc, height: Float) {
    val span = min(arc.width * .13f, arcShadowLimit) * (.6f + .4f * arc.depth)
    val bend = min(2f * arc.radius, arc.edge - arc.tangent)
    if (0f >= bend) {
      return
    }
    // Both the rounded leading edge and the free edge hover above the open book.
    // Their shadows point away from each other and stay visible across the spine.
    canvas.let {
      it.save()
      it.scale(-1f, 1f)
      castEdge(it, -arc.tangent, height, span, arc.depth)
      it.restore()
    }
    castEdge(canvas, arc.edge, height, span, arc.depth)
    canvas.let { target ->
      target.save()
      target.translate(arc.tangent, 0f)
      target.scale(bend, 1f)
      paint.let {
        it.shader = roll
        it.alpha = (255f * arc.depth).toInt()
      }
      target.drawRect(0f, 0f, 1f, height, paint)
      target.restore()
    }
  }

  private fun castEdge(canvas: Canvas, edge: Float, height: Float, span: Float, depth: Float) {
    canvas.let { target ->
      target.save()
      target.translate(edge, 0f)
      // A glint on the top sheet keeps its edge visible against dark paper.
      paint.let {
        it.shader = null
        it.color = Color.WHITE
        it.alpha = (36f * depth).toInt()
      }
      target.drawRect(-glintWidth, 0f, 0f, height, paint)
      target.scale(span, 1f)
      paint.let {
        it.shader = cast
        it.alpha = (255f * depth).toInt()
      }
      target.drawRect(0f, 0f, 1f, height, paint)
      target.restore()
    }
  }

  private fun edgeShadow(canvas: Canvas, fold: CornerFold, span: Float) {
    // Work in the reflected sheet's coordinates. Its two free edges are perpendicular
    // even during diagonal pulls. The exposed page masks the strips beyond the bend.
    canvas.let {
      it.save()
      it.concat(reflection(fold))
      it.translate(fold.originX, fold.originY)
      it.scale(if (fold.corner.right) { span } else { -span }, if (fold.corner.bottom) { span } else { -span })
      paint.shader = cast
      it.drawRect(0f, -fold.height / span, 1f, 0f, paint)
      paint.shader = cross
      it.drawRect(-fold.width / span, 0f, 0f, 1f, paint)
      paint.shader = tip
      it.drawRect(0f, 0f, 1f, 1f, paint)
      it.restore()
    }
  }

  inline fun draw(canvas: Canvas, fold: CornerFold, paper: Int, drawPaper: () -> Unit, drawSpine: () -> Unit, drawContent: (Int) -> Unit) {
    if (.4f > fold.distance) {
      return
    }
    val remaining = 2f * fold.width - fold.reach
    if (.4f > remaining) {
      drawPaper()
      drawContent(fold.corner.direction)
      drawSpine()
      return
    }
    val depth = shadowDepth(fold.distance / (2f * fold.width))
    val radius = min(foldRadiusBase + foldRadiusRange * depth, min(fold.distance * .30f, remaining * .5f))
    val dx = fold.normalX * radius
    val dy = fold.normalY * radius
    paths(fold)
    paint.alpha = (255f * depth).toInt()
    edgeShadow(canvas, fold, radius * .50f)
    canvas.let {
      it.save()
      if (fold.spread) {
        it.clipRect(fold.leafLeft, 0f, fold.leafLeft + fold.width, fold.height)
      }
      it.clipPath(exposed)
      drawPaper()
      drawContent(fold.corner.direction)
      drawSpine()
      gradient(it, cast, fold.creaseX, fold.creaseY, -dx, -dy)
      it.restore()
    }

    canvas.let {
      it.save()
      it.clipPath(back)
      // The curved back extends past the straight reflected sheet. Cover the entire arc
      // before reflecting the ink, or the next page and its shadow bleed through the gap.
      drawPaper()
      it.save()
      it.concat(reflection(fold))
      it.clipRect(fold.leafLeft, 0f, fold.leafLeft + fold.width, fold.height)
      if (fold.spread) {
        // The verso of the right leaf becomes the next left page (and vice versa).
        // At rest these two reflections cancel, leaving the destination text upright.
        it.scale(-1f, 1f, fold.width, 0f)
        drawContent(fold.corner.direction)
      } else {
        drawContent(0)
      }
      it.restore()
      if (!fold.spread) {
        it.drawColor((paper and 0x00ffffff) or 0xce000000.toInt())
      }
      val tint = if (.18f > Color.luminance(paper)) { 0x00ffffff } else { 0 }
      it.drawColor(tint or ((18f * depth).toInt() shl 24))
      gradient(it, roll, fold.creaseX, fold.creaseY, dx, dy)
      it.restore()
    }
  }
}
