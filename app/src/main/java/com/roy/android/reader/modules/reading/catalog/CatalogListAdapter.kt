package com.roy.android.reader.modules.reading.catalog

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.annotation.IdRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Mark
import com.roy.android.reader.modules.reading.readingRipple
import com.roy.android.reader.modules.reading.readingText
import com.roy.android.reader.parser.Position

data class CatalogRow(val chapter: Int, val title: String, val mark: Mark? = null) {
  val key = mark?.id ?: chapter.toString()
}

internal class CatalogListAdapter : BaseListAdapter<CatalogRow, CatalogListAdapter.Holder>() {
  class Holder(parent: ViewGroup) : RecyclerView.ViewHolder(LinearLayout(parent.context)) {
    private val context = parent.context
    val title = context.readingText(R.id.title, 0, 16).also {
      it.minHeight = 52.dpi
      it.gravity = Gravity.CENTER_VERTICAL
      it.ellipsize = TextUtils.TruncateAt.END
      it.setPaddingRelative(0, 0, 32.dpi, 0)
      it.maxLines = 1
    }
    val note = detail(R.id.note, 16, 3, 8)
    val excerpt = detail(R.id.excerpt, 14, 4, 16)
    val divider = View(context).apply {
      this.id = R.id.divider
      this.alpha = .08f
    }

    init {
      (itemView as LinearLayout).let {
        it.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        it.orientation = LinearLayout.VERTICAL
        it.readingRipple()
        it.setPaddingRelative(16.dpi, 0, 16.dpi, 0)
        it.addView(title, MATCH_PARENT, WRAP_CONTENT)
        it.addView(note)
        it.addView(excerpt)
        it.addView(divider, MATCH_PARENT, 1.dpi)
      }
    }

    private fun detail(@IdRes id: Int, sp: Int, lines: Int, margin: Int) = context.readingText(id, 0, sp).also { label ->
      label.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also {
        it.marginEnd = 32.dpi
        it.bottomMargin = margin.dpi
      }
      label.ellipsize = TextUtils.TruncateAt.END
      label.maxLines = lines
      label.visibility = View.GONE
    }
  }

  var onJump: ((Position) -> Unit)? = null
  var onEdit: ((Mark) -> Unit)? = null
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
    return Holder(parent)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val row = item(position)
    val mark = row.mark
    val active = position == selected
    holder.run {
      itemView.let {
        it.isSelected = active
        it.setClickAction(row.key) { onJump?.invoke(Position(row.chapter, mark?.start ?: 0)) }
        val editListener = mark?.let { selectedMark ->
          View.OnLongClickListener {
            null != onEdit?.invoke(selectedMark)
          }
        }
        it.setOnLongClickListener(editListener)
        it.isLongClickable = null != mark
      }
      title.let {
        it.text = row.title
        it.setTextColor(if (active) { colors.accent } else { colors.ink })
        it.setTypeface(it.typeface, if (active) { Typeface.BOLD } else { Typeface.NORMAL })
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
            this.setSpan(BackgroundColorSpan(mark.color), 0, this.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
          }
        }
        it.setTextColor(colors.ink)
      }
      divider.setBackgroundColor(colors.ink)
    }
  }
}
