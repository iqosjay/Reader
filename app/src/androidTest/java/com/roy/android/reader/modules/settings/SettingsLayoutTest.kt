package com.roy.android.reader.modules.settings

import android.graphics.Color
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.descendants
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.library.ItemRowView
import com.roy.android.reader.modules.library.isHeader
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsLayoutTest {
  @Test
  fun categoriesAreNonInteractiveAndPreferenceRowsCanBeReused() = runBlocking(Dispatchers.Main) {
    val context = ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().targetContext, R.style.Theme_Reader)
    val parent = FrameLayout(context)
    val palette = Palette(Color.WHITE, Palette.accent(context, Color.WHITE), false, false)
    val settings = SettingsPresenter().use { it.rows(context.repo, Bundle.EMPTY).first() }
    val keys = settings.map { it.key }
    assertTrue(SettingsRowKeys.APPEARANCE in keys)
    assertEquals(SettingsRowKeys.RESET_THEME, keys[keys.indexOf(SettingsRowKeys.APPEARANCE) + 1])

    for (withIcons in listOf(true, false)) {
      val rows = if (withIcons) { settings } else { Options().readingRows(context) }
      assertEquals(if (withIcons) { 3 } else { 4 }, rows.count { it.isHeader })
      val adapter = SettingsAdapter(this, { _, _ -> }, withIcons)
      adapter.render(rows, palette)
      val header = adapter.onCreateViewHolder(parent, adapter.getItemViewType(0))
      val preference = adapter.onCreateViewHolder(parent, adapter.getItemViewType(1))
      for ((index, row) in rows.withIndex()) {
        if (row.isHeader) {
          adapter.onBindViewHolder(header, index)
          val label = (header.itemView as ViewGroup).descendants.single { R.id.label == it.id } as TextView
          assertFalse(header.itemView.isClickable)
          assertTrue(ViewCompat.isAccessibilityHeading(label))
          assertEquals(if (withIcons) { 72.dpi } else { 16.dpi }, label.paddingStart)
          assertEquals(palette.actionText, label.currentTextColor)
        } else {
          adapter.onBindViewHolder(preference, index)
          val view = preference.itemView as ItemRowView
          assertTrue(view.isClickable)
          assertEquals(withIcons, view.icon.isVisible)
          assertEquals(palette.actionIcon, view.icon.currentTextColor)
          assertEquals(if (row.detail.isBlank()) { 56.dpi } else { 72.dpi }, view.minimumHeight)
          assertEquals(null != row.checked, view.checkBox.isVisible)
          assertEquals(row.checked ?: false, view.checkBox.isChecked)
        }
      }
    }
  }
}
