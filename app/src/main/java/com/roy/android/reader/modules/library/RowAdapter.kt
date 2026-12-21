package com.roy.android.reader.modules.library

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.ViewUtils.clearClickAction
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.detail.BookDetailRowView
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.theme.Typography
import kotlinx.coroutines.CoroutineScope

private const val HEADER_PREFIX = "#"

data class Row(
  val key: String,
  val title: String = "",
  val detail: String = "",
  val icon: String = "",
  val book: Book? = null,
  val color: Int? = null,
  val selected: Boolean = false,
  val checked: Boolean? = null,
  val draggable: Boolean = false
)

internal val Row.isHeader get() = key.startsWith(HEADER_PREFIX)

fun View.round(color: Int, radius: Int, ripple: Boolean = false) {
  val shape = GradientDrawable().apply {
    this.cornerRadius = radius.dpf
    this.setColor(color)
  }
  background = if (ripple) { RippleDrawable(ColorStateList.valueOf(0x30000000), shape, null) } else { shape }
  clipToOutline = true
}

open class RowAdapter(
  protected val scope: CoroutineScope,
  protected val click: (Row, Boolean) -> Unit
) : BaseListAdapter<Row, RowAdapter.Holder>() {
  class Holder(views: View) : RecyclerView.ViewHolder(views) {
    val cover = when (views) {
      is BookRowView       -> views.cover
      is BookDetailRowView -> views.cover
      is HeroRowView       -> views.cover
      else                 -> null
    }
    val checkBox = when (views) {
      is ItemRowView -> views.checkBox
      is BookRowView -> views.checkBox
      else           -> null
    }

    init {
      // The whole row is the touch and accessibility target, including the checkbox.
      checkBox?.let { box ->
        ViewCompat.setAccessibilityDelegate(itemView, object : AccessibilityDelegateCompat() {
          override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            if (box.isVisible) {
              info.let {
                it.className = CheckBox::class.java.name
                it.isCheckable = true
                it.isChecked = box.isChecked
              }
            }
          }
        })
      }
    }
  }

  protected var palette = Palette(0, 0, false, false)
    private set
  private var checkTint = checkColors(palette)

  private fun checkColors(colors: Palette) = ColorStateList(
    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
    intArrayOf(colors.actionControl, colors.muted)
  )

  protected fun TextView.showLabel(value: String, foreground: Int) {
    text = value
    setTextColor(foreground)
  }

  protected fun ProgressBar.showProgress(value: Int) {
    progressTintList = ColorStateList.valueOf(palette.ink)
    progress = value
  }

  protected fun placeholder(row: Row) = if (palette.eink) { palette.brand } else { row.color ?: palette.brand }

  fun recolor(colors: Palette) {
    val changed = colors.primary != palette.primary || colors.accent != palette.accent || colors.dark != palette.dark || colors.eink != palette.eink
    palette = colors
    if (changed) {
      checkTint = checkColors(colors)
      notifyItemRangeChanged(0, itemCount)
    }
  }

  fun render(rows: List<Row>, colors: Palette) {
    recolor(colors)
    updateItems(rows)
  }

  override fun key(data: Row) = data.key

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    return Holder(ItemRowView(parent.context))
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val row = item(position)
    holder.let { views ->
      views.itemView.let { view ->
        val interactive = !row.isHeader && ShelfRowKeys.QUICK != row.key
        if (interactive) {
          view.setClickAction(row.key) { click(row, false) }
        } else {
          view.clearClickAction()
        }
        view.isClickable = interactive
        view.isFocusable = interactive
        view.isSelected = row.selected
      }
      views.checkBox?.let {
        it.isVisible = null != row.checked
        it.buttonTintList = checkTint
        it.isChecked = row.checked ?: false
      }
    }
    bind(holder, row)
  }

  protected open fun bind(holder: Holder, row: Row) {
    val views = holder.itemView as ItemRowView
    views.run {
      val header = row.isHeader && !row.key.contains(':')
      label.let {
        it.text = row.title
        it.textSize = if (header) { 14f } else { 16f }
        it.setTypeface(Typography.regular(it.context), if (header || row.selected) { Typeface.BOLD } else { Typeface.NORMAL })
        it.setTextColor(when {
          row.selected -> palette.actionText
          header       -> palette.ink
          else         -> palette.text
        })
      }
      detail.let {
        it.typeface = Typography.regular(it.context)
        it.isVisible = row.detail.isNotBlank()
        it.text = row.detail
        it.setTextColor(palette.muted)
      }
      isActivated = row.checked ?: row.selected
      selectedMark.let {
        it.isVisible = row.selected && null == row.checked
        it.setColorFilter(palette.actionControl)
      }
      icon.let {
        it.text = row.icon
        it.isVisible = row.icon.isNotBlank() || null != row.color
        it.setTextColor(row.color?.let { value -> Palette.contrast(value) } ?: palette.actionIcon)
        if (null == row.color) {
          it.background = null
        } else {
          it.round(row.color, 8)
        }
      }
    }
  }

  override fun onViewRecycled(holder: Holder) {
    holder.cover?.clear()
    super.onViewRecycled(holder)
  }
}
