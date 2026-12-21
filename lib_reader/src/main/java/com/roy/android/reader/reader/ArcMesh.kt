package com.roy.android.reader.reader

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Distances from the binding, before mirroring for a backward turn. */
internal class SpreadArc(val width: Float, progress: Float) {
  private val fraction = progress.coerceIn(0f, 1f)
  val depth = sqrt(4f * fraction * (1f - fraction))
  val travel = fraction * width
  val edge = width - 2f * travel

  // A quarter circle consumes more paper than its projected width. Keep it shorter
  // than either side of the bend, even as the leaf starts lifting or settles flat.
  val radius = .15f * width * depth * depth
  val arcLength = (PI * .5).toFloat() * radius
  val tangent = -travel + (arcLength - radius)
}

/** Project the upper sheet onto the screen, using its free edge as the only animation input. */
internal class ArcMesh {
  companion object {
    const val COLUMNS = 64
    const val ROWS = 12
  }

  val vertices = FloatArray(2 * (COLUMNS + 1) * (ROWS + 1))

  fun project(width: Float, height: Float, edge: Float) {
    val right = edge.coerceIn(0f, width)
    val travel = 1f - right / width
    // Once the paper has lifted, it rolls past the viewport boundary.
    val release = ((travel - .12f) / .12f).coerceIn(0f, 1f)
    val compression = travel.coerceAtMost(.24f) - .06f * release * release
    val crest = (.225f - .52f * travel).coerceAtLeast(0f)
    val lift = .1f * height * sqrt(travel * (2f - travel))
    for (column in 0..COLUMNS) {
      val u = column.toFloat() / COLUMNS
      val spine = 1f - u
      val x = u - travel + compression * spine * spine * spine
      val profile = if (x < crest) {
        val d = ((crest - x) / maxOf(.145f, crest)).coerceAtMost(1f)
        sqrt(1f - d * d)
      } else {
        val d = (x - crest) / (1f - crest)
        val t = d * (1f + .4f * (1f - d))
        1f - t * t * (3f - 2f * t)
      }
      val rise = lift * profile
      val screenX = if (COLUMNS == column) { right } else { x * width }
      projectColumn(column, screenX, height, rise)
    }
  }

  fun projectSpread(arc: SpreadArc, height: Float) {
    val lift = .1f * height * arc.depth
    val flat = arc.width - arc.travel - arc.arcLength
    for (column in 0..COLUMNS) {
      // Paper already laid down on the far side is drawn upright on the backing
      // spread. Collapse its front face to the tangent so it cannot show through.
      val distance = arc.width * column / COLUMNS - arc.travel
      val x: Float
      val rise: Float
      when {
        0f >= distance           -> {
          x = arc.tangent
          rise = lift * .5f
        }
        distance < arc.arcLength -> {
          val angle = distance / arc.radius
          x = arc.tangent + arc.radius * (1f - cos(angle))
          rise = lift * .5f * (1f + sin(angle))
        }
        else                     -> {
          x = distance - arc.travel
          val t = ((distance - arc.arcLength) / flat).coerceIn(0f, 1f)
          rise = lift * (1f - .75f * t * t * (3f - 2f * t))
        }
      }
      projectColumn(column, if (COLUMNS == column) { arc.edge } else { x }, height, rise)
    }
  }

  private fun projectColumn(column: Int, x: Float, height: Float, rise: Float) {
    var offset = 2 * column
    for (row in 0..ROWS) {
      val v = row.toFloat() / ROWS
      vertices[offset] = x
      vertices[offset + 1] = v * height + (2f * v - 1f) * rise
      offset += 2 * (COLUMNS + 1)
    }
  }
}
