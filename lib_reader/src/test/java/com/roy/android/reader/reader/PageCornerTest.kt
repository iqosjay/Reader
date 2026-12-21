package com.roy.android.reader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCornerTest {
  private val width = 400f
  private val height = 640f
  // Feed pixels directly so these geometry tests stay independent of Android resources.
  private val cornerTargetSize = 96f
  private val minimumGrip = 48f
  private val flingThreshold = 1000f

  private fun hit(x: Float, y: Float, mode: Mode = Mode.CURL, eink: Boolean = false) =
    PageCorner.hit(x, y, width, height, cornerTargetSize, mode, eink)

  private fun near(expected: Float, actual: Float) = assertEquals(expected, actual, .001f)

  @Test
  fun paperShadowFadesAtBothEdgesAndIsSymmetricOnReversal() {
    near(0f, shadowDepth(-.01f))
    near(0f, shadowDepth(0f))
    near(1f, shadowDepth(.5f))
    near(0f, shadowDepth(1f))
    near(0f, shadowDepth(1.01f))
    var previous = 0f
    for (step in 1..50) {
      val fraction = step / 100f
      val depth = shadowDepth(fraction)
      assertTrue(depth in previous..1f)
      near(depth, shadowDepth(1f - fraction))
      previous = depth
    }
  }

  @Test
  fun turnDirectionChoosesTheSideAndTheMidpointBelongsToTheBottom() {
    for (y in listOf(0f, 319.99f)) {
      assertEquals(PageCorner.TOP_LEFT, PageCorner.forTurn(false, y, height))
      assertEquals(PageCorner.TOP_RIGHT, PageCorner.forTurn(true, y, height))
    }
    for (y in listOf(320f, height)) {
      assertEquals(PageCorner.BOTTOM_LEFT, PageCorner.forTurn(false, y, height))
      assertEquals(PageCorner.BOTTOM_RIGHT, PageCorner.forTurn(true, y, height))
    }
  }

  @Test
  fun straightTurnsIncludeBothEdgesOfTheMiddleThird() {
    val top = height / 3f
    val bottom = height * 2f / 3f
    assertFalse(PageCorner.straight(top - .01f, height))
    assertTrue(PageCorner.straight(top, height))
    assertTrue(PageCorner.straight(height / 2f, height))
    assertTrue(PageCorner.straight(bottom, height))
    assertFalse(PageCorner.straight(bottom + .01f, height))
  }

  @Test
  fun allAnimatedPageModesIncludeEachCornerBoundary() {
    for (mode in listOf(Mode.CURL, Mode.COVER, Mode.SLIDE, Mode.ARC)) {
      assertEquals(PageCorner.TOP_LEFT, hit(96f, 96f, mode))
      assertEquals(PageCorner.TOP_RIGHT, hit(304f, 96f, mode))
      assertEquals(PageCorner.BOTTOM_LEFT, hit(96f, 544f, mode))
      assertEquals(PageCorner.BOTTOM_RIGHT, hit(304f, 544f, mode))
    }
    assertEquals(PageCorner.TOP_LEFT, hit(0f, 0f))
    assertEquals(PageCorner.BOTTOM_RIGHT, hit(width, height))
    assertNull(hit(97f, 0f))
    assertNull(hit(width, 543f))
    assertNull(PageCorner.hit(49f, 0f, width, height, 48f, Mode.CURL, false))
  }

  @Test
  fun ordinaryEdgesAndUnavailablePagesDoNotStartFolds() {
    assertNull(hit(width / 2, 0f))
    assertNull(hit(0f, height / 2))
    assertNull(hit(width / 2, height / 2))
    assertNull(hit(-1f, 0f))
    assertNull(hit(0f, -1f))
    assertNull(hit(width + 1, height))
    assertNull(hit(width, height + 1))
    assertNull(hit(0f, 0f, Mode.SCROLL))
    assertNull(hit(0f, 0f, Mode.INSTANT))
    assertNull(hit(0f, 0f, eink = true))
    assertNull(PageCorner.hit(0f, 0f, 0f, height, cornerTargetSize, Mode.CURL, false))
    assertNull(PageCorner.hit(0f, 0f, width, 0f, cornerTargetSize, Mode.CURL, false))
  }

  @Test
  fun leftCornersGoBackAndRightCornersGoForwardOnlyWhenPulledInward() {
    for (corner in PageCorner.entries) {
      val right = PageCorner.TOP_RIGHT == corner || PageCorner.BOTTOM_RIGHT == corner
      val inward = if (right) { -1f } else { 1f }
      assertEquals(if (right) { 1 } else { -1 }, corner.direction)
      near(1f, corner.inward(inward))
      near(-1f, corner.inward(-inward))
      assertTrue(corner.startsFold(inward, 0f))
      assertFalse(corner.startsFold(-inward, 0f))
      for (dy in listOf(20f, -20f)) {
        assertFalse(corner.startsFold(0f, dy))
        assertFalse(corner.startsFold(10f * inward, dy))
        assertTrue(corner.startsFold(11f * inward, dy))
      }
    }
  }

  @Test
  fun distanceThresholdYieldsToAnInwardFlingOrAReversal() {
    for (corner in PageCorner.entries) {
      val fling = if (corner.right) { -1000f } else { 1000f }
      assertFalse(corner.commits(0f, width, fling, flingThreshold))
      assertFalse(corner.commits(95f, width, 0f, flingThreshold))
      assertTrue(corner.commits(96f, width, 0f, flingThreshold))
      assertFalse(corner.commits(1f, width, .999f * fling, flingThreshold))
      assertTrue(corner.commits(1f, width, fling, flingThreshold))
      assertTrue(corner.commits(width, width, -.999f * fling, flingThreshold))
      assertFalse(corner.commits(width, width, -fling, flingThreshold))
      assertTrue(corner.commits(1f, width, fling / 2, 500f))
    }
  }

  private fun CornerFold.assertReflection() {
    near(tipX, reflectX(originX, originY))
    near(tipY, reflectY(originX, originY))
    near(originX, reflectX(tipX, tipY))
    near(originY, reflectY(tipX, tipY))
    near(startX, reflectX(startX, originY))
    near(originY, reflectY(startX, originY))
    near(endX, reflectX(endX, endY))
    near(endY, reflectY(endX, endY))
  }

  @Test
  fun aFullyEngagedGripFollowsTheFingerAndMirrorsTheRoundedCrease() {
    for (corner in PageCorner.entries) {
      val grip = if (corner.right) { 380f } else { 20f }
      val x = if (corner.right) { 280f } else { 120f }
      val y = if (corner.bottom) { 480f } else { 160f }
      CornerFold(corner, width, height).run {
        follow(grip, x, y, minimumGrip)
        near(x, tipX)
        near(y, tipY)
        near(if (corner.right) { 218.33333f } else { 181.66667f }, creaseX)
        near(if (corner.bottom) { 620f } else { 20f }, creaseY)
        near(125f, sideControl)
        assertReflection()
      }
    }
  }

  @Test
  fun straightMiddleTurnKeepsAVerticalCreaseEvenAsTheFingerMovesUpOrDown() {
    val corner = PageCorner.forTurn(true, 320f, height)
    CornerFold(corner, width, height, straight = true).run {
      for (y in listOf(80f, 320f, 600f)) {
        follow(320f, 200f, y, minimumGrip)
        near(200f, reach)
        near(0f, lift)
        near(300f, startX)
        near(startX, endX)
        near(275f, creaseX)
        near(height, creaseY)
        assertTrue(sideControl.isInfinite())
        assertReflection()
      }
      pull(240f, 180f)
      near(0f, lift)
      near(250f, creaseX)
    }
  }

  @Test
  fun curvedTurnKeepsFollowingTheFingerIntoTheMiddleThird() {
    CornerFold(PageCorner.TOP_RIGHT, width, height).run {
      follow(320f, 200f, 240f, minimumGrip)
      near(200f, reach)
      near(240f, lift)
      near(131f, creaseX)
      near(30f, creaseY)
      assertFalse(crossesPage)
      assertReflection()
      follow(320f, 200f, 0f, minimumGrip)
      near(275f, creaseX)
      near(0f, creaseY)
      assertTrue(crossesPage)
      assertReflection()
    }
  }

  @Test
  fun steepPullLimitsTheBendAtTheSpineWithoutChangingItsAngle() {
    CornerFold(PageCorner.TOP_LEFT, width, height).run {
      follow(0f, 100f, 500f, minimumGrip)
      near(20.51282f, reach)
      near(5f * reach, lift)
      near(width, 1.5f * startX)
      near(269.23077f, creaseX)
      near(12.82051f, creaseY)
      assertReflection()
    }
  }

  @Test
  fun reversingAcrossTheGripFlattensThePageAndAllowsAnotherPull() {
    CornerFold(PageCorner.TOP_RIGHT, width, height).run {
      follow(380f, 260f, 80f, minimumGrip)
      near(140f, reach)
      near(80f, lift)
      // Half of the minimum grip distance absorbs half of the original finger offset.
      follow(380f, 356f, 80f, minimumGrip)
      near(34f, reach)
      near(40f, lift)
      for (x in listOf(380f, 396f)) {
        follow(380f, x, 80f, minimumGrip)
        near(0f, distance)
        near(originX, creaseX)
        near(originY, creaseY)
        assertReflection()
      }
      follow(380f, 260f, 80f, minimumGrip)
      near(260f, tipX)
      near(80f, tipY)
      assertReflection()
    }
  }

  @Test
  fun diagonalCreaseMirrorsAcrossBothAxesAndBisectsThePull() {
    for (corner in PageCorner.entries) {
      val right = PageCorner.TOP_RIGHT == corner || PageCorner.BOTTOM_RIGHT == corner
      val bottom = PageCorner.BOTTOM_LEFT == corner || PageCorner.BOTTOM_RIGHT == corner
      CornerFold(corner, width, height).run {
        pull(120f, 160f)
        near(if (right) { width } else { 0f }, originX)
        near(if (bottom) { height } else { 0f }, originY)
        near(if (right) { 280f } else { 120f }, tipX)
        near(if (bottom) { 480f } else { 160f }, tipY)
        near(200f, distance)
        near(if (right) { -.6f } else { .6f }, normalX)
        near(if (bottom) { -.8f } else { .8f }, normalY)
        near(if (right) { 233.33333f } else { 166.66667f }, startX)
        assertFalse(crossesPage)
        near(originX, endX)
        near(if (bottom) { 515f } else { 125f }, endY)
        assertReflection()
      }
    }
  }

  @Test
  fun verticalPullStaysFlatAndHorizontalPullHasAVerticalCrease() {
    CornerFold(PageCorner.BOTTOM_RIGHT, width, height).run {
      pull(0f, 120f)
      near(0f, distance)
      near(originX, tipX)
      near(originY, tipY)
      for (dy in listOf(0f, -20f)) {
        pull(200f, dy)
        assertTrue(crossesPage)
        near(300f, startX)
        near(300f, endX)
        near(0f, endY)
        assertReflection()
      }
    }
  }

  @Test
  fun shallowCreaseReachesTheFarEdgeIncludingItsExactCorner() {
    CornerFold(PageCorner.TOP_LEFT, width, height).run {
      pull(384f, 128f)
      assertTrue(crossesPage)
      near(0f, endX)
      near(height, endY)
      assertReflection()
      pull(320f, 40f)
      assertTrue(crossesPage)
      near(162.5f, startX)
      near(82.5f, endX)
      near(height, endY)
      assertReflection()
    }
  }

  @Test
  fun liftIsLimitedByBothTheSpineAndPageHeight() {
    CornerFold(PageCorner.TOP_LEFT, width, height).run {
      pull(80f, 500f)
      near(240f, lift)
      near(width, startX)
      assertReflection()
    }
    CornerFold(PageCorner.BOTTOM_LEFT, width, 100f).run {
      pull(80f, 500f)
      near(100f, lift)
      near(0f, tipY)
      assertReflection()
    }
  }

  @Test
  fun cancellingAPartialFoldClearsTheCreaseAndReflection() {
    for (corner in PageCorner.entries) {
      CornerFold(corner, width, height).run {
        pull(320f, 40f)
        assertTrue(crossesPage)
        pull(80f, 5f)
        assertTrue(crossesPage)
        assertFalse(corner.commits(distance, width, 0f, flingThreshold))
        assertReflection()
        pull(0f, 0f)
        near(0f, distance)
        near(0f, normalX)
        near(0f, normalY)
        assertFalse(crossesPage)
        near(originX, startX)
        near(originX, endX)
        near(originY, endY)
        near(originX, tipX)
        near(originY, tipY)
        assertReflection()
      }
    }
  }

  @Test
  fun spreadFoldLandsOnTheOppositeLeafWithUprightText() {
    val leaf = 600.5f
    for (corner in PageCorner.entries) {
      val fold = CornerFold(corner, leaf, 720f, spread = true)
      fold.run {
        val outer = if (corner.right) { 2f * leaf } else { 0f }
        near(outer, originX)
        for (step in 0..100) {
          pull(2f * leaf * step / 100f, 120f)
          val tangent = originX + (1f + bend) * (startX - originX)
          assertTrue(tangent in (leafLeft - .001f)..(leafLeft + leaf + .001f))
          assertTrue(creaseX in (leafLeft - .001f)..(leafLeft + leaf + .001f))
        }
        near(leaf, creaseX)
        near(0f, bend)
        near(2f * leaf - outer, tipX)
        for (x in listOf(0f, 188f, leaf, 910f, 2f * leaf)) {
          near(x, reflectX(2f * leaf - x, 300f))
          near(300f, reflectY(2f * leaf - x, 300f))
        }
        follow(outer, 2f * leaf - outer, originY, minimumGrip)
        near(2f * leaf, reach)
        follow(outer, outer, originY, minimumGrip)
        near(0f, reach)
      }
    }
  }

  @Test
  fun committedFoldStopsAtTwoPageWidthsWithTheCreaseOnTheSpine() {
    for (corner in PageCorner.entries) {
      CornerFold(corner, width, height).run {
        for (dx in listOf(800f, 900f)) {
          pull(dx, 40f)
          near(800f, reach)
          near(0f, lift)
          near(if (corner.right) { -400f } else { 800f }, tipX)
          near(originY, tipY)
          assertTrue(crossesPage)
          near(width - originX, startX)
          near(startX, endX)
          near(height - originY, endY)
          assertReflection()
        }
      }
    }
  }
}
