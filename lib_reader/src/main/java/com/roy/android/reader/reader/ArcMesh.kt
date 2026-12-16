package com.roy.android.reader.reader

import kotlin.math.sqrt

/** Project the upper sheet onto the screen, using its free edge as the only animation input. */
internal class ArcMesh {
  companion object {
    const val COLUMNS = 64
    const val ROWS = 12
  }

  val vertices = FloatArray(2 * (COLUMNS + 1) * (ROWS + 1))

  fun project(width: Float, height: Float, edge: Float, hinged: Boolean = false) {
    val right = edge.coerceIn(0f, width)
    val travel = 1f - right / width
    // The spine stays put during the initial pull, then slips off the left edge.
    val release = ((travel - .12f) / .12f).coerceIn(0f, 1f)
    val compression = travel.coerceAtMost(.24f) - .06f * release * release
    val crest = (.225f - .52f * travel).coerceAtLeast(0f)
    val lift = .1f * height * sqrt(travel * (2f - travel))
    for (column in 0..COLUMNS) {
      val u = column.toFloat() / COLUMNS
      val spine = 1f - u
      val x = if (hinged) {
        // A bound leaf rotates about a fixed spine. Only the free edge can rise.
        u * (right / width) * (1f + .2f * travel * spine)
      } else {
        u - travel + compression * spine * spine * spine
      }
      val profile = if (hinged) {
        u * (2f - u)
      } else if (x < crest) {
        val d = ((crest - x) / maxOf(.145f, crest)).coerceAtMost(1f)
        sqrt(1f - d * d)
      } else {
        val d = (x - crest) / (1f - crest)
        val t = d * (1f + .4f * (1f - d))
        1f - t * t * (3f - 2f * t)
      }
      val rise = lift * profile
      val screenX = if (COLUMNS == column) right else x * width
      var offset = 2 * column
      for (row in 0..ROWS) {
        val v = row.toFloat() / ROWS
        vertices[offset] = screenX
        vertices[offset + 1] = v * height + (2f * v - 1f) * rise
        offset += 2 * (COLUMNS + 1)
      }
    }
  }
}
