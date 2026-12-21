package com.roy.android.reader.modules.theme

import android.graphics.Color
import android.os.Bundle
import android.os.Parcelable
import android.util.SparseArray
import android.view.ContextThemeWrapper
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.SeekBar
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.textfield.TextInputEditText
import com.roy.android.reader.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeColorPickerTest {
  private fun picker() = ThemeColorPicker(ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().targetContext, R.style.Theme_Reader))

  @Test
  fun bindingIsSilentAndHexAndAccessibleSlidersStayInSync() = runBlocking(Dispatchers.Main) {
    val view = picker()
    val input = view.descendants.filterIsInstance<TextInputEditText>().single()
    val hue = view.descendants.filterIsInstance<SeekBar>().single { 360 == it.max }
    val colors = mutableListOf<Int>()
    view.onColorChanged = { colors.add(it) }
    view.bindColor(Color.RED)
    assertEquals("#FF0000", input.text.toString())
    assertTrue(colors.isEmpty())

    input.setText("00ff00")
    assertEquals(120, hue.progress)
    val arguments = Bundle().apply {
      this.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 240f)
    }
    assertTrue(hue.performAccessibilityAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, arguments))
    assertEquals("#0000FF", input.text.toString())
    assertEquals(listOf(Color.GREEN, Color.BLUE), colors)
  }

  @Test
  fun incompleteOrMalformedInputKeepsTheLastColorUntilValid() = runBlocking(Dispatchers.Main) {
    val view = picker()
    val input = view.descendants.filterIsInstance<TextInputEditText>().single()
    val colors = mutableListOf<Int>()
    val validity = mutableListOf<Boolean>()
    view.onColorChanged = { colors.add(it) }
    view.onValidityChanged = { validity.add(it) }
    for (text in listOf("", "#123", "12345Z", "#11223344")) {
      input.setText(text)
      assertFalse(view.valid)
    }
    assertTrue(colors.isEmpty())
    input.setText("#00FF00")
    assertTrue(view.valid)
    assertEquals(listOf(false, true), validity)
    assertEquals(listOf(Color.GREEN), colors)
  }

  @Test
  fun restoreKeepsUnfinishedHexAndAchromaticChannelsUntilAnExplicitReplacement() = runBlocking(Dispatchers.Main) {
    val original = picker().apply { this.id = View.generateViewId() }
    val field = original.descendants.filterIsInstance<TextInputEditText>().single()
    original.bindColor(Color.GREEN)
    field.setText("#000000")
    field.setText("#0a")
    field.setSelection(2)
    val state = SparseArray<Parcelable>()
    original.saveHierarchyState(state)
    original.bindColor(Color.BLUE)

    val restored = picker().apply { this.id = original.id }
    val input = restored.descendants.filterIsInstance<TextInputEditText>().single()
    val colors = mutableListOf<Int>()
    val validity = mutableListOf<Boolean>()
    restored.onColorChanged = { colors.add(it) }
    restored.onValidityChanged = { validity.add(it) }
    restored.restoreHierarchyState(state)
    restored.bindColor(Color.BLACK)
    assertFalse(restored.valid)
    assertTrue(validity.isEmpty())
    assertEquals("#0a", input.text.toString())
    assertEquals(2, input.selectionStart)
    assertEquals(listOf(120, 100, 0), restored.descendants.filterIsInstance<SeekBar>().map { it.progress }.toList())

    restored.bindColor(Color.BLACK, force = true)
    assertTrue(restored.valid)
    assertEquals("#000000", input.text.toString())
    assertTrue(colors.isEmpty())
    assertEquals(listOf(true), validity)
  }
}
