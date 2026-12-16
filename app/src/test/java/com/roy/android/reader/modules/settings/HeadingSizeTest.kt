package com.roy.android.reader.modules.settings

import com.roy.android.reader.database.Options
import com.roy.android.reader.reader.ReadingStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadingSizeTest {
  @Test
  fun defaultMatchesTheRendererAndRespectsExplicitSizes() {
    assertEquals(30, ReadingStyle().titleSize)
    assertEquals(30, Options().setting("title"))
    assertEquals(26, Options().change("title", 26).setting("title"))
    assertEquals(30, Options().change("title", 99).setting("title"))
    assertEquals(20, Options().setting("size"))
  }
}
