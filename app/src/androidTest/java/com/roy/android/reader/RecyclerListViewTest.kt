package com.roy.android.reader

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roy.android.reader.common.widgets.EmptyView
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecyclerListViewTest {
  @Test
  fun rowsOnlyHandleInputWhileACallbackIsPresent() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val adapter = RowAdapter()
        adapter.render(listOf(Row("first")), host.appearance.value)
        val holder = adapter.onCreateViewHolder(FrameLayout(host), 0)
        adapter.onBindViewHolder(holder, 0)
        assertFalse(holder.itemView.isClickable)
        var clicks = 0
        adapter.onRowClick = { row, long ->
          assertEquals("first", row.key)
          assertFalse(long)
          ++clicks
        }
        adapter.onBindViewHolder(holder, 0)
        assertTrue(holder.itemView.performClick())
        assertEquals(1, clicks)
        adapter.onRowClick = null
        adapter.onBindViewHolder(holder, 0)
        assertFalse(holder.itemView.isClickable)
        assertFalse(holder.itemView.performClick())
        assertEquals(1, clicks)
      }
    }
  }


  @Test
  fun internalEmptyStateFollowsLoadingSearchAndUndo() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val rows = RowAdapter().apply { this.recolor(host.appearance.value) }
        val title = host.getString(R.string.empty_marks)
        val hint = host.getString(R.string.empty_marks_hint)
        val list = RecyclerListView(host).apply {
          this.layoutManager = LinearLayoutManager(host)
          this.isEmptyViewEnabled = false
          this.emptyText = title
          this.emptyHint = hint
          this.emptyIcon = R.drawable.ic_empty_marks
          this.adapter = rows
        }
        host.addContentView(list, FrameLayout.LayoutParams(MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        fun description() = list.createAccessibilityNodeInfo().contentDescription?.toString()
        assertNull(description())
        list.isEmptyViewEnabled = true
        list.measure(
          View.MeasureSpec.makeMeasureSpec(host.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(host.resources.displayMetrics.heightPixels, View.MeasureSpec.AT_MOST)
        )
        list.layout(0, 0, list.measuredWidth, list.measuredHeight)
        assertTrue(0 < list.height)
        assertEquals("$title\n$hint", description())
        list.let {
          it.emptyText = host.getString(R.string.no_matches)
          it.emptyHint = ""
        }
        assertEquals(host.getString(R.string.no_matches), description())
        val mark = Row("mark:1")
        rows.updateItems(listOf(mark))
        assertNull(description())
        list.let {
          it.emptyText = title
          it.emptyHint = hint
        }
        rows.removeItem(0)
        assertEquals("$title\n$hint", description())
        rows.updateItems(listOf(mark))
        assertNull(description())
      }
    }
  }

  @Test
  fun emptyViewFollowsAdapterChangesAndReattachment() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val empty = EmptyView(host)
        val original = RowAdapter().apply { this.recolor(host.appearance.value) }
        val list = RecyclerListView(host).apply {
          this.layoutManager = LinearLayoutManager(host)
          this.emptyView = empty
          this.adapter = original
        }
        val container = FrameLayout(host).apply {
          this.addView(list)
          this.addView(empty)
        }
        host.addContentView(container, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        assertEquals(View.VISIBLE, empty.visibility)
        original.updateItems(listOf(Row("first")))
        assertEquals(View.GONE, empty.visibility)
        original.removeItem(0)
        assertEquals(View.VISIBLE, empty.visibility)

        list.isEmptyViewEnabled = false
        assertEquals(View.GONE, empty.visibility)
        list.isEmptyViewEnabled = true
        assertEquals(View.VISIBLE, empty.visibility)

        val replacement = RowAdapter().apply { this.recolor(host.appearance.value) }
        replacement.updateItems(listOf(Row("second")))
        list.swapAdapter(replacement, true)
        assertFalse(original.hasObservers())
        assertEquals(View.GONE, empty.visibility)
        replacement.removeItem(0)
        assertEquals(View.VISIBLE, empty.visibility)

        container.removeView(list)
        assertEquals(View.GONE, empty.visibility)
        container.addView(list, 0)
        assertEquals(View.VISIBLE, empty.visibility)
        replacement.updateItems(listOf(Row("third")))
        assertEquals(View.GONE, empty.visibility)
        replacement.removeItem(0)
        assertEquals(View.VISIBLE, empty.visibility)
        list.adapter = null
        assertFalse(replacement.hasObservers())
        assertEquals(View.GONE, empty.visibility)
      }
    }
  }
}
