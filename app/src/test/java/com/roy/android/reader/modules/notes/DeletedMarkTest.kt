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
    assertTrue(deletion.startTimer())
    now += 2300L
    assertFalse(deletion.startTimer())
    assertEquals(2700, deletion.remaining)
    now += 2699L
    assertEquals(1, deletion.remaining)
    ++now
    assertEquals(0, deletion.remaining)
    now += 100L
    assertEquals(0, deletion.remaining)
  }
}
