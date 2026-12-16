package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ReadingCatalogPageBinding

internal abstract class CatalogPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  @get:StringRes abstract val label: Int
  @get:StringRes protected abstract val emptyText: Int
  @get:DrawableRes protected abstract val emptyIcon: Int
  val rows = CatalogListAdapter()
  private val views = ReadingCatalogPageBinding.inflate(LayoutInflater.from(context), this, true)
  private val manager = LinearLayoutManager(context)
  private val scroller = CatalogScroller(views.list, views.handle, manager)
  private var anchor = 0

  init {
    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    views.list.let {
      it.layoutManager = manager
      it.adapter = rows
    }
    views.handle.setClickAction { scrollToAnchor() }
  }

  fun colors(colors: CatalogColors) {
    views.empty.let {
      it.setTextColor(colors.muted)
      it.compoundDrawableTintList = ColorStateList.valueOf(colors.muted)
    }
    rows.colors(colors)
  }

  fun update(data: List<CatalogRow>) {
    rows.updateItems(data)
    views.empty.let {
      it.isVisible = data.isEmpty()
      if (data.isEmpty()) {
        it.setText(emptyText)
        it.setCompoundDrawablesRelativeWithIntrinsicBounds(0, emptyIcon, 0, 0)
      }
    }
  }

  fun showError() {
    views.empty.let {
      it.isVisible = 0 == rows.itemCount
      it.setText(R.string.load_failed)
      it.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
    }
  }

  protected fun focusChapter(index: Int) {
    anchor = index
    scrollToAnchor()
  }

  private fun scrollToAnchor() {
    views.list.stopScroll()
    manager.scrollToPositionWithOffset(anchor, 0)
  }

  fun setup(animated: Boolean) {
    if (!animated) {
      views.list.itemAnimator = null
    }
    views.handle.contentDescription = resources.getString(if (R.string.contents == label) R.string.catalog_current_chapter else R.string.catalog_back_to_top)
  }

  fun release() {
    scroller.release()
    views.list.adapter = null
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
