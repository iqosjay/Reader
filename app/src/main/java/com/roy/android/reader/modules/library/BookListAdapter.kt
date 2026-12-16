package com.roy.android.reader.modules.library

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.RowBookBinding
import com.roy.android.reader.databinding.RowHeroBinding
import com.roy.android.reader.databinding.RowQuickBinding
import com.roy.android.reader.databinding.RowSortBinding
import com.roy.android.reader.widgets.BookCover
import kotlinx.coroutines.CoroutineScope

class BookListAdapter(scope: CoroutineScope, click: (Row, Boolean) -> Unit) : RowAdapter(scope, click) {
  override fun getItemViewType(position: Int): Int {
    val row = item(position)
    return when (row.key) {
      "hero"  -> R.layout.row_hero
      "quick" -> R.layout.row_quick
      "sort"  -> R.layout.row_sort
      else    -> if (null == row.book) R.layout.row_item else R.layout.row_book
    }
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val inflater = LayoutInflater.from(parent.context)
    return when (viewType) {
      R.layout.row_hero  -> Holder(RowHeroBinding.inflate(inflater, parent, false))
      R.layout.row_quick -> Holder(RowQuickBinding.inflate(inflater, parent, false))
      R.layout.row_sort  -> Holder(RowSortBinding.inflate(inflater, parent, false))
      R.layout.row_book  -> Holder(RowBookBinding.inflate(inflater, parent, false))
      else               -> super.onCreateViewHolder(parent, viewType)
    }
  }

  fun visibleCover(list: RecyclerView, id: String): BookCover? {
    for (index in 0 until list.childCount) {
      val holder = list.getChildViewHolder(list.getChildAt(index)) as? Holder ?: continue
      val cover = holder.cover ?: continue
      if (BookCover.nameFor(id) == cover.transitionName && cover.isShown && cover.isLaidOut) {
        return cover
      }
    }
    return null
  }

  override fun bind(holder: Holder, row: Row) {
    when (val views = holder.views) {
      is RowHeroBinding  -> views.run {
        val book = row.book
        val surface = if (palette.eink) palette.surface else ColorUtils.blendARGB(palette.surface, 0xffecd5a6.toInt(), if (palette.dark) .06f else .22f)
        root.round(surface, 8)
        illustration.let {
          it.isVisible = !palette.eink
          it.alpha = if (palette.dark) .5f else 1f
        }
        cover.let {
          it.isVisible = null != book
          holder.cover = it
          if (null != book) {
            it.bind(scope, book, placeholder(row), false)
          } else {
            it.clear()
          }
        }
        eyebrow.showLabel(row.icon, palette.ink)
        headline.showLabel(row.title, palette.text)
        author.let {
          it.isVisible = null != book
          it.showLabel(book?.displayAuthor(it.context).orEmpty(), palette.muted)
        }
        chapter.let {
          it.isVisible = row.detail.isNotEmpty()
          it.showLabel(row.detail, palette.muted)
        }
        action.let {
          it.setText(if (null == book) R.string.import_action else R.string.continue_action)
          it.round(palette.brand, 4)
          it.setTextColor(palette.onBrand)
        }
      }
      is RowQuickBinding -> views.root.let { bar ->
        listOf("history", "notes", "stats", "groups").forEachIndexed { index, action ->
          (bar.getChildAt(index) as ViewGroup).let { slot ->
            (slot.getChildAt(0) as TextView).setTextColor(palette.ink)
            (slot.getChildAt(1) as TextView).setTextColor(palette.text)
            slot.setClickAction(action) { click(Row(action), false) }
          }
        }
      }
      is RowSortBinding  -> views.run {
        heading.showLabel(row.title, palette.text)
        order.setTextColor(palette.muted)
        choice.showLabel(row.detail, palette.muted)
      }
      is RowBookBinding  -> views.run {
        val book = requireNotNull(row.book)
        val checked = row.checked ?: false
        holder.cover = cover
        cover.bind(scope, book, placeholder(row), !palette.eink)
        root.let {
          it.isActivated = checked
          it.setOnLongClickListener {
            click(row, true)
            true
          }
        }
        label.showLabel(row.title, if (checked) palette.ink else palette.text)
        detail.showLabel(row.detail, palette.muted)
        percent.showLabel(root.context.getString(R.string.unit_percent, book.progress), palette.muted)
        meter.showProgress(book.progress)
        more.let {
          it.isVisible = null == row.checked
          it.setTextColor(palette.muted)
          it.setClickAction(row.key) { click(row, false) }
        }
      }
      else               -> super.bind(holder, row)
    }
  }
}
