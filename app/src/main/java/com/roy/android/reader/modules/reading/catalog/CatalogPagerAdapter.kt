package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.database.Mark
import com.roy.android.reader.parser.Position

internal class CatalogPagerAdapter(context: Context) : BaseListAdapter<CatalogPage, CatalogPagerAdapter.Holder>() {
  class Holder(page: CatalogPage) : RecyclerView.ViewHolder(page)

  val bookmarks = CatalogBookmarksView(context)
  val thoughts = CatalogThoughtsView(context)
  val chapters = CatalogContentsView(context)
  private val pages = listOf(bookmarks, thoughts, chapters)
  val contentsIndex = pages.indexOf(chapters)

  var animated = true
  var onJump: ((Position) -> Unit)? = null
    set(value) {
      field = value
      pages.forEach { it.rows.onJump = value }
    }
  var onEdit: ((Mark) -> Unit)? = null
    set(value) {
      field = value
      pages.forEach { it.rows.onEdit = value }
    }

  init {
    updateItems(pages)
  }

  override fun key(data: CatalogPage) = data.label.toString()

  fun label(position: Int) = item(position).label

  // Each fixed page owns a list and its scroll position for the lifetime of the drawer.
  override fun getItemViewType(position: Int) = position

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val page = item(viewType)
    page.setup(animated)
    return Holder(page)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {}

  fun colors(colors: CatalogColors) = pages.forEach { it.colors(colors) }

  fun showError() = pages.forEach { it.showError() }

  fun release() {
    onJump = null
    onEdit = null
    pages.forEach { it.release() }
  }
}
