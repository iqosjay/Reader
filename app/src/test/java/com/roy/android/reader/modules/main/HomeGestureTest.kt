package com.roy.android.reader.modules.main

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGestureTest {
  @Test
  fun buttonFollowsTheFingerEvenOnAShortList() {
    val drag = FloatingButtonDrag(8)
    drag.begin()
    assertEquals(null, drag.move(1f, -7f))
    assertEquals(false, drag.move(3f, -10f))
    assertEquals(null, drag.move(4f, -110f))
    assertEquals(null, drag.move(5f, -102f))
    assertEquals(true, drag.move(6f, -99f))
    assertEquals(null, drag.move(6f, 55f))
    assertEquals(false, drag.move(7f, 45f))
    drag.begin()
    assertEquals(true, drag.move(-3f, 11f))
  }

  @Test
  fun horizontalAndCancelledGesturesNeverToggleTheButton() {
    val drag = FloatingButtonDrag(8)
    for (dx in listOf(-33f, 33f, 12f)) {
      drag.begin()
      assertEquals(null, drag.move(dx, -10f))
      assertEquals(null, drag.move(dx, 90f))
    }
    drag.begin()
    drag.cancel()
    assertEquals(null, drag.move(0f, 100f))
  }

  @Test
  fun ignoresSmallMotionAndSeparatesEveryDirection() {
    assertEquals(HomeGesture.WAIT, HomeGesture.resolve(8f, 6f, 8))
    assertEquals(HomeGesture.DRAWER, HomeGesture.resolve(25f, 8f, 8))
    assertEquals(HomeGesture.SWIPE, HomeGesture.resolve(-25f, 8f, 8))
    assertEquals(HomeGesture.PULL, HomeGesture.resolve(9f, 17f, 8))
    assertEquals(HomeGesture.SCROLL, HomeGesture.resolve(10f, -17f, 8))
    assertEquals(HomeGesture.SCROLL, HomeGesture.resolve(11f, 10f, 8))
  }
}
