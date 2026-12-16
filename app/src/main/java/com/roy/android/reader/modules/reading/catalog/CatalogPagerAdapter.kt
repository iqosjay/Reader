package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.database.Mark
import com.roy.android.reader.parser.Position

internal class CatalogPagerAdapter(
  context: Context,
  animated: Boolean,
  jump: (Position) -> Unit,
  edit: (Mark) -> Unit
) : BaseListAdapter<CatalogPage, CatalogPagerAdapter.Holder>() {
  class Holder(page: CatalogPage) : RecyclerView.ViewHolder(page)

  val bookmarks = CatalogBookmarksView(context)
  val thoughts = CatalogThoughtsView(context)
  val chapters = CatalogContentsView(context)
  private val pages = listOf(bookmarks, thoughts, chapters)
  val contentsIndex = pages.indexOf(chapters)

  init {
    pages.forEach { page ->
      page.setup(animated)
      page.rows.let {
        it.jump = jump
        it.edit = edit
      }
    }
    updateItems(pages)
  }

  override fun key(data: CatalogPage) = data.label.toString()

  fun label(position: Int) = item(position).label

  // Each fixed page owns a list and its scroll position for the lifetime of the drawer.
  override fun getItemViewType(position: Int) = position

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(item(viewType))

  override fun onBindViewHolder(holder: Holder, position: Int) {}

  fun colors(colors: CatalogColors) = pages.forEach { it.colors(colors) }

  fun showError() = pages.forEach { it.showError() }

  fun release() = pages.forEach { it.release() }
}
