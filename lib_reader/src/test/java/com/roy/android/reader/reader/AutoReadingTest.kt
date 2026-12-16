package com.roy.android.reader.reader

import com.roy.android.reader.parser.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoReadingTest {
  @Test
  fun scrollKeepsAnExactAnchorUntilItPassesTheLineOrChapter() {
    val anchor = Position(2, 117)
    assertEquals(anchor, scrollAnchor(anchor, 2, 105, true))
    assertEquals(Position(2, 130), scrollAnchor(anchor, 2, 130, true))
    assertEquals(Position(3, 0), scrollAnchor(anchor, 3, 0, true))
    assertEquals(Position(2, 80), scrollAnchor(anchor, 2, 80, false))
  }

  @Test
  fun shortLastSheetStopsAtTheBottomOfTheViewport() {
    assertEquals(0, scrollLimit(320, 900))
    assertEquals(0, scrollLimit(900, 900))
    assertEquals(120, scrollLimit(760 + 260, 900))
  }

  @Test
  fun adjustingSpeedWhilePausedDoesNotChangeTheAnchor() {
    PageClock().run {
      setRunning(0L, true, 10)
      setRunning(2500L, false, 10)
      setRunning(3000L, false, 20)
      setRunning(3500L, true, 20)
      setRunning(3500L, false, 20)
      setRunning(100000L, true, 20)
      assertEquals(0.25, fraction(100000L), 0.000001)
      assertEquals(15000L, remainingMillis(100000L))
    }
  }

  @Test
  fun pausedTimeDoesNotAdvanceTheDivider() {
    val clock = PageClock()
    clock.run {
      setRunning(100L, true, 20)
      setRunning(5100L, false, 20)
      assertEquals(0.25, fraction(65000L), 0.000001)
      setRunning(65000L, true, 20)
      assertEquals(0.5, fraction(70000L), 0.000001)
      assertEquals(10000L, remainingMillis(70000L))
    }
  }

  @Test
  fun changingSpeedAdjustsOnlyTheRemainingTime() {
    PageClock().run {
      setRunning(0L, true, 20)
      setRunning(5000L, true, 20)
      setRunning(10000L, true, 10)
      assertEquals(0.5, fraction(10000L), 0.000001)
      assertEquals(5000L, remainingMillis(10000L))
      assertEquals(1.0, fraction(15000L), 0.000001)
      consume(15000L)
      assertEquals(0.0, fraction(15000L), 0.000001)
      assertEquals(0.1, fraction(16000L), 0.000001)
    }
  }

  @Test
  fun scrollDistanceIsIndependentOfFrameRate() {
    fun distance(frames: Int): Double {
      val clock = PageClock()
      clock.setRunning(0L, true, 10)
      var pages = 0.0
      for (frame in 1..frames) {
        val now = 10000L * frame / frames
        pages += clock.fraction(now)
        clock.consume(now)
      }
      return pages
    }
    assertEquals(1.0, distance(600), 0.000001)
    assertEquals(1.0, distance(1200), 0.000001)
  }

  @Test
  fun aLateFrameCannotSkipPagesOrCarryOverAfterStopping() {
    PageClock().run {
      setRunning(0L, true, 5)
      assertEquals(1.0, fraction(90000L), 0.000001)
      consume(90000L)
      assertEquals(0.0, fraction(90000L), 0.000001)
      reset()
      assertEquals(0.0, fraction(200000L), 0.000001)
    }
  }

  @Test
  fun autoTemporarilyReplacesTheManualLayout() {
    ReadingStyle(mode = Mode.CURL, spread = true).run {
      assertEquals(PageLayout(false, 2), pageLayout(true, null))
      assertEquals(PageLayout(false, 1), pageLayout(true, AutoMode.COVER))
      assertEquals(PageLayout(true, 1), pageLayout(true, AutoMode.SCROLL))
      assertEquals(PageLayout(false, 2), pageLayout(true, null))
      assertEquals(PageLayout(false, 1), pageLayout(false, null))
    }
    ReadingStyle(mode = Mode.SCROLL).run {
      assertEquals(PageLayout(false, 1), pageLayout(false, AutoMode.COVER))
      assertEquals(PageLayout(true, 1), pageLayout(false, null))
    }
  }

  @Test
  fun electronicInkKeepsInstantPagesAndTheConfiguredSpread() {
    ReadingStyle(mode = Mode.INSTANT, eink = true).run {
      assertEquals(PageLayout(false, 2), pageLayout(true, AutoMode.COVER))
      assertEquals(PageLayout(false, 2), pageLayout(true, AutoMode.SCROLL))
      assertEquals(PageLayout(false, 1), pageLayout(false, AutoMode.SCROLL))
    }
    val instant = ReadingStyle(mode = Mode.INSTANT)
    assertEquals(PageLayout(true, 1), instant.pageLayout(true, AutoMode.SCROLL))
  }
}
