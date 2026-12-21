package com.roy.android.reader.modules.settings

import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.reader.ReadingStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadingSizeTest {
  @Test
  fun defaultMatchesTheRendererAndRespectsExplicitSizes() {
    assertEquals(30, ReadingStyle().titleSize)
    assertEquals(30, Options().setting(PreferenceKeys.TITLE_SIZE))
    assertEquals(26, Options().change(PreferenceKeys.TITLE_SIZE, 26).setting(PreferenceKeys.TITLE_SIZE))
    assertEquals(30, Options().change(PreferenceKeys.TITLE_SIZE, 99).setting(PreferenceKeys.TITLE_SIZE))
    assertEquals(20, Options().setting(PreferenceKeys.FONT_SIZE))
  }
}
