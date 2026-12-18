package com.roy.android.reader.modules.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningMotionTest {
  @Test
  fun interruptedOpeningRetracesOnlyTheElapsedTime() {
    for (millis in 0L..OpeningMotion.DURATION) {
      val from = millis.toFloat() / OpeningMotion.DURATION
      val duration = OpeningMotion.returnDuration(from)
      assertEquals(millis, duration)
      if (0L < duration) {
        for (step in 0L..duration) {
          val elapsed = step.toFloat() / duration
          val opening = (millis - step).toFloat() / OpeningMotion.DURATION
          val returning = OpeningMotion.returnFraction(from, elapsed)
          assertEquals(OpeningMotion.expansion(opening), OpeningMotion.expansion(returning), .000001f)
        }
      }
    }
  }

  @Test
  fun closingRetracesOpeningFromFullPageToCover() {
    assertEquals(1f, OpeningMotion.expansion(0f, closing = true), 0f)
    assertEquals(0f, OpeningMotion.expansion(1f, closing = true), 0f)
    for (millis in 0L..OpeningMotion.DURATION) {
      val elapsed = millis.toFloat() / OpeningMotion.DURATION
      val remaining = (OpeningMotion.DURATION - millis).toFloat() / OpeningMotion.DURATION
      assertEquals(OpeningMotion.expansion(remaining), OpeningMotion.expansion(elapsed, closing = true), .000001f)
    }
  }

  @Test
  fun coverPassesTheSpineAtMaximumLift() {
    val edgeOn = OpeningMotion.expansion(.5f)
    assertEquals(.5f, edgeOn, .001f)
    assertEquals(1f, OpeningMotion.coverWidth(0f), .001f)
    assertEquals(0f, OpeningMotion.coverWidth(edgeOn), .001f)
    assertEquals(-1f, OpeningMotion.coverWidth(1f), .001f)
    assertEquals(0f, OpeningMotion.lift(0f), .001f)
    assertEquals(1f, OpeningMotion.lift(edgeOn), .001f)
    assertEquals(0f, OpeningMotion.lift(1f), .001f)
  }

  @Test
  fun coverStaysWithinOnePageWidthAndTurnsContinuously() {
    var scale = 0f
    var width = 1f
    for (millis in 0L..OpeningMotion.DURATION) {
      val fraction = millis.toFloat() / OpeningMotion.DURATION
      val nextScale = OpeningMotion.expansion(fraction)
      val nextWidth = OpeningMotion.coverWidth(nextScale)
      assertTrue(nextScale in scale..1f)
      assertTrue(nextWidth in -1f..width)
      assertTrue(.01f > width - nextWidth)
      assertTrue(OpeningMotion.lift(nextScale) in 0f..1f)
      scale = nextScale
      width = nextWidth
    }
    assertEquals(1f, scale, .001f)
  }
}
