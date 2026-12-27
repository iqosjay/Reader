package com.roy.android.reader.modules.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingMenuMotionTest {
  private val closed = FloatingMenuMotion()
  private val open = FloatingMenuMotion(1f, 1f, 1f, 1f)

  @Test
  fun disabledAnimationsReachEitherEndpoint() {
    assertEquals(open, closed.towards(true, 1f))
    assertEquals(closed, open.towards(false, 1f))
  }

  @Test
  fun networkThenDeviceUnfoldFromTheBottom() {
    val early = closed.towards(true, .16f)
    assertTrue(0f < early.network)
    assertEquals(0f, early.device, 0f)
    val middle = closed.towards(true, .24f)
    assertTrue(middle.network > middle.device)
    assertTrue(0f < middle.device)
  }

  @Test
  fun deviceClosesFirstAndNetworkClosesLast() {
    val early = open.towards(false, .17f)
    assertTrue(early.device < early.network)
    val late = open.towards(false, .56f)
    assertEquals(0f, late.device, 0f)
    assertTrue(0f < late.network)
  }

  @Test
  fun bothActionsHaveTheSameOvershoot() {
    val network = closed.towards(true, 172f / 300f).network
    assertTrue(1f < network)
    assertEquals(network, closed.towards(true, 200f / 300f).device, .0001f)
  }

  @Test
  fun reversingAtAnyFrameDoesNotJumpOrAccumulateOvershoot() {
    for (step in 0..100) {
      val opening = closed.towards(true, step / 100f)
      val closing = open.towards(false, step / 100f)
      assertEquals(opening, opening.towards(false, 0f))
      assertEquals(closing, closing.towards(true, 0f))
      assertEquals(closed, opening.towards(false, 1f))
      assertEquals(open, closing.towards(true, 1f))
      assertTrue(opening.device in 0f..1.05f)
      assertTrue(opening.network in 0f..1.05f)
    }
  }
}
