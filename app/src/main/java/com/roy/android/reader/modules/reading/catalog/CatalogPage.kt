package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.widgets.RecyclerListView

internal abstract class CatalogPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  @get:StringRes abstract val label: Int
  @get:StringRes protected abstract val emptyText: Int
  @get:DrawableRes protected abstract val emptyIcon: Int
  val rows = CatalogListAdapter()
  private val list = RecyclerListView(context).apply {
    this.id = R.id.list
    this.isSaveEnabled = false
    this.isEmptyViewEnabled = false
  }
  private val handle = FrameLayout(context).apply {
    this.id = R.id.handle
    this.isFocusable = true
    this.visibility = INVISIBLE
    val grip = ImageView(context).apply {
      this.elevation = 4.dpf
      this.isDuplicateParentStateEnabled = true
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      this.setBackgroundResource(R.drawable.catalog_scroll_background)
      this.setImageResource(R.drawable.ic_catalog_scroll)
    }
    this.addView(grip, LayoutParams(24.dpi, 36.dpi, Gravity.CENTER))
  }
  private val manager = LinearLayoutManager(context)
  private val scroller = CatalogScroller(list, handle, manager)
  private var anchor = 0

  init {
    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    addView(list)
    addView(handle, LayoutParams(48.dpi, 48.dpi, Gravity.TOP or Gravity.END))
    list.let {
      it.layoutManager = manager
      it.adapter = rows
    }
    handle.setClickAction { scrollToAnchor() }
  }

  fun colors(colors: CatalogColors) {
    list.setEmptyColors(colors.ink, colors.muted)
    rows.colors(colors)
  }

  fun update(data: List<CatalogRow>) {
    rows.updateItems(data)
    configureEmptyView(emptyText, emptyIcon)
  }

  fun showError() = configureEmptyView(R.string.load_failed, 0)

  private fun configureEmptyView(@StringRes text: Int, @DrawableRes icon: Int) {
    list.let {
      it.emptyText = resources.getText(text)
      it.emptyIcon = icon
      // The drawer can be visible before its first chapter or annotation query finishes.
      if (!it.isEmptyViewEnabled) {
        it.isEmptyViewEnabled = true
      }
    }
  }

  protected fun focusChapter(index: Int) {
    anchor = index
    scrollToAnchor()
  }

  private fun scrollToAnchor() {
    list.stopScroll()
    manager.scrollToPositionWithOffset(anchor, 0)
  }

  fun setup(animated: Boolean) {
    if (!animated) {
      list.itemAnimator = null
    }
    val description = if (R.string.contents == label) {
      R.string.catalog_current_chapter
    } else {
      R.string.catalog_back_to_top
    }
    handle.contentDescription = resources.getString(description)
  }

  fun release() {
    scroller.release()
    list.adapter = null
    rows.let {
      it.jump = {}
      it.edit = {}
    }
  }
}

internal class CatalogBookmarksView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : CatalogPage(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  override val label = R.string.catalog_bookmarks
  override val emptyText = R.string.catalog_empty_bookmarks
  override val emptyIcon = R.drawable.ic_catalog_bookmarks
}

internal class CatalogThoughtsView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : CatalogPage(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  override val label = R.string.catalog_thoughts
  override val emptyText = R.string.catalog_empty_thoughts
  override val emptyIcon = R.drawable.ic_catalog_thoughts
}

internal class CatalogContentsView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : CatalogPage(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  override val label = R.string.contents
  override val emptyText = R.string.catalog_empty_chapters
  override val emptyIcon = R.drawable.ic_catalog_bookmarks

  fun current(chapter: Int) {
    if (0 < rows.itemCount) {
      val index = chapter.coerceIn(0, rows.itemCount - 1)
      rows.select(index)
      focusChapter(index)
    }
  }
}
