package com.roy.android.reader

import android.view.View
import android.widget.CheckBox
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.util.ViewUtils.CLICK_INTERVAL
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewUtilsTest {
  @Test
  fun defaultClickIntervalAllowsAnotherTapAfter200ms() = runBlocking(Dispatchers.Main) {
    assertEquals(200L, CLICK_INTERVAL)
    var calls = 0
    View(InstrumentationRegistry.getInstrumentation().targetContext).run {
      setClickAction { ++calls }
      performClick()
      performClick()
      assertEquals(1, calls)
      delay(CLICK_INTERVAL.milliseconds)
      performClick()
      assertEquals(2, calls)
    }
  }

  @Test
  fun duplicateClicksAreLocalAndDoNotToggleTheCheckBoxBack() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val context = instrumentation.targetContext
      val calls = mutableListOf<String>()
      val box = CheckBox(context)
      val other = View(context)
      box.setClickAction { calls.add("box") }
      other.setClickAction { calls.add("other") }
      repeat(2) {
        box.performClick()
        other.performClick()
      }
      assertTrue(box.isChecked)
      assertEquals(listOf("box", "other"), calls)
    }
  }

  @Test
  fun rebindKeepsTheIntervalOnlyForTheSameItem() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.runOnMainSync {
      val calls = mutableListOf<String>()
      val row = View(instrumentation.targetContext)
      row.run {
        setClickAction("a") { calls.add("a") }
        performClick()
        setClickAction("a") { calls.add("duplicate") }
        performClick()
        setClickAction("b") { calls.add("b") }
        performClick()
        clearClickAction()
        assertFalse(performClick())
      }
      assertEquals(listOf("a", "b"), calls)
    }
  }
}
