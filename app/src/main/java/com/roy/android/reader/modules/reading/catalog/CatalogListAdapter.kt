package com.roy.android.reader.modules.reading.catalog

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Mark
import com.roy.android.reader.databinding.RowCatalogBinding
import com.roy.android.reader.parser.Position

internal data class CatalogRow(val chapter: Int, val title: String, val mark: Mark? = null) {
  val key = mark?.id ?: chapter.toString()
}

internal class CatalogListAdapter : BaseListAdapter<CatalogRow, CatalogListAdapter.Holder>() {
  class Holder(val views: RowCatalogBinding) : RecyclerView.ViewHolder(views.root)

  var jump: (Position) -> Unit = {}
  var edit: (Mark) -> Unit = {}
  private var colors = CatalogColors()
  private var selected = RecyclerView.NO_POSITION

  override fun key(data: CatalogRow) = data.key

  fun colors(next: CatalogColors) {
    if (colors != next) {
      colors = next
      notifyItemRangeChanged(0, itemCount)
    }
  }

  fun select(index: Int) {
    if (index == selected) {
      return
    }
    val previous = selected
    selected = index
    if (previous in 0 until itemCount) {
      notifyItemChanged(previous)
    }
    if (index in 0 until itemCount) {
      notifyItemChanged(index)
    }
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    return Holder(RowCatalogBinding.inflate(LayoutInflater.from(parent.context), parent, false))
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val row = item(position)
    val mark = row.mark
    val active = position == selected
    holder.views.run {
      root.let {
        it.isSelected = active
        it.setClickAction(row.key) { jump(Position(row.chapter, mark?.start ?: 0)) }
        it.setOnLongClickListener(if (null == mark) null else View.OnLongClickListener {
          edit(mark)
          true
        })
        it.isLongClickable = null != mark
      }
      title.let {
        it.text = row.title
        it.setTextColor(if (active) colors.accent else colors.ink)
        it.setTypeface(it.typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
      }
      note.let {
        it.isVisible = !mark?.note.isNullOrBlank()
        it.text = mark?.note
        it.setTextColor(colors.ink)
      }
      excerpt.let {
        it.isVisible = null != mark
        it.text = if (null == mark || 0 == mark.color) {
          mark?.excerpt
        } else {
          SpannableString(mark.excerpt).apply {
            setSpan(BackgroundColorSpan(mark.color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
          }
        }
        it.setTextColor(colors.ink)
      }
      divider.setBackgroundColor(colors.ink)
    }
  }
}
