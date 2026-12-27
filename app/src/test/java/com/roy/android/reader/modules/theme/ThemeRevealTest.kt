package com.roy.android.reader.modules.theme

import kotlin.math.hypot
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRevealTest {
  @Test
  fun radiusCoversAllCornersForPortraitLandscapeAndSplitScreen() {
    for ((width, height) in listOf(1080 to 2376, 2376 to 1080, 411 to 563)) {
      val corners = listOf(0 to 0, width to 0, 0 to height, width to height)
      val origins = corners + listOf(width / 2 to height / 2, width / 5 to height * 3 / 4)
      for ((x, y) in origins) {
        val farthest = corners.maxOf { (cx, cy) -> hypot((cx - x).toDouble(), (cy - y).toDouble()) }
        val radius = revealRadius(width, height, x.toFloat(), y.toFloat())
        assertTrue(radius.toDouble() in farthest..(farthest + 1.01))
      }
    }
  }
}
