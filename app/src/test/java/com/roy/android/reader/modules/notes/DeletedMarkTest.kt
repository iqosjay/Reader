package com.roy.android.reader.modules.notes

import com.roy.android.reader.database.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeletedMarkTest {
  @Test
  fun queuedTimeDoesNotCountAndRotationCannotRestartUndo() {
    var now = 100L
    val mark = Mark("id", "book", 2, 5, 9, "text", "note", 0)
    val deletion = DeletedMark(mark) { now }
    now += 800L
    assertEquals(5000, deletion.remaining)
    assertEquals(5, deletion.secondsLeft.value)
    assertTrue(deletion.startTimer())
    now += 2300L
    assertFalse(deletion.startTimer())
    assertEquals(2700, deletion.remaining)
    assertEquals(700, deletion.tick())
    assertEquals(3, deletion.secondsLeft.value)
    now += 2699L
    assertEquals(1, deletion.remaining)
    ++now
    assertEquals(0, deletion.remaining)
    now += 100L
    assertEquals(0, deletion.remaining)
  }

  @Test
  fun countdownRoundsUpAndSkipsZeroAtTheDeadline() {
    var now = 0L
    val mark = Mark("id", "book", 2, 5, 9, "text", "note", 0)
    val deletion = DeletedMark(mark) { now }
    assertTrue(deletion.startTimer())
    for (seconds in 5 downTo 1) {
      assertEquals(1000, deletion.tick())
      assertEquals(seconds, deletion.secondsLeft.value)
      now += 999L
      assertEquals(1, deletion.tick())
      assertEquals(seconds, deletion.secondsLeft.value)
      ++now
    }
    assertEquals(0, deletion.tick())
    assertEquals(1, deletion.secondsLeft.value)
  }
}
