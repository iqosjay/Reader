package com.roy.android.reader.modules.library

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.widgets.BookCover
import kotlinx.coroutines.CoroutineScope

class BookListAdapter(private val scope: CoroutineScope) : RowAdapter() {
  internal var onDragStart: ((Holder) -> Unit)? = null
  internal var onMoveBook: ((Holder, Int) -> Boolean)? = null

  internal fun canDrag(position: Int) = position in 0 until itemCount && item(position).draggable

  internal fun moveBook(from: Int, to: Int) = canDrag(from) && canDrag(to) && moveItem(from, to)

  internal fun shelfIds() = (0 until itemCount).mapNotNull { index ->
    item(index).takeIf { it.draggable }?.book?.id
  }

  override fun getItemViewType(position: Int): Int {
    val row = item(position)
    return when (row.key) {
      ShelfRowKeys.HERO   -> HERO
      ShelfRowKeys.QUICK  -> QUICK
      PreferenceKeys.SORT -> SORT
      else                -> if (null == row.book) { 0 } else { BOOK }
    }
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    return when (viewType) {
      HERO  -> Holder(HeroRowView(parent.context))
      QUICK -> Holder(QuickRowView(parent.context))
      SORT  -> Holder(SortRowView(parent.context))
      BOOK  -> bookHolder(BookRowView(parent.context))
      else  -> super.onCreateViewHolder(parent, viewType)
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun bookHolder(views: BookRowView): Holder {
    val holder = Holder(views)
    views.dragHandle.let { handle ->
      // The handle owns the gesture. Screen readers can move one row without dragging.
      handle.setOnTouchListener { _, event ->
        if (MotionEvent.ACTION_DOWN == event.actionMasked && canDrag(holder.bindingAdapterPosition)) {
          onDragStart?.invoke(holder)
        }
        true
      }
      ViewCompat.addAccessibilityAction(handle, handle.context.getString(R.string.move_book_up)) { _, _ ->
        onMoveBook?.invoke(holder, -1) ?: false
      }
      ViewCompat.addAccessibilityAction(handle, handle.context.getString(R.string.move_book_down)) { _, _ ->
        onMoveBook?.invoke(holder, 1) ?: false
      }
    }
    return holder
  }

  fun visibleCover(list: RecyclerView, id: String): BookCover? {
    val name = BookCover.nameFor(id)
    for (index in 0 until list.childCount) {
      val holder = list.getChildViewHolder(list.getChildAt(index)) as? Holder ?: continue
      val cover = holder.cover ?: continue
      if (RecyclerView.NO_POSITION != holder.bindingAdapterPosition && name == cover.transitionName &&
        cover.isAttachedToWindow && cover.isShown && cover.isLaidOut && 0 < cover.width && 0 < cover.height) {
        return cover
      }
    }
    return null
  }

  override fun bind(holder: Holder, row: Row) {
    when (val views = holder.itemView) {
      is HeroRowView  -> views.run {
        val book = row.book
        round(palette.primaryContainer, 16)
        elevation = if (palette.eink) { 0f } else { 1.dpf }
        illustration.let {
          it.isVisible = !palette.eink
          it.setColorFilter(palette.onPrimaryContainer)
          it.alpha = .64f
        }
        cover.let {
          it.elevation = if (palette.eink) { 0f } else { 3.dpf }
          it.isVisible = null != book
          if (null != book) {
            it.bind(scope, book, placeholder(row), false)
          } else {
            it.clear()
          }
        }
        eyebrow.showLabel(row.icon, palette.onPrimaryContainer)
        headline.showLabel(row.title, palette.onPrimaryContainer)
        author.let {
          it.isVisible = null != book
          it.showLabel(book?.displayAuthor(it.context).orEmpty(), palette.onPrimaryContainer)
        }
        chapter.let {
          it.isVisible = row.detail.isNotEmpty()
          it.showLabel(row.detail, palette.onPrimaryContainer)
        }
        action.let {
          it.setText(if (null == book) { R.string.import_action } else { R.string.continue_action })
          it.round(palette.primary, 24)
          it.setTextColor(palette.onPrimary)
        }
      }
      is QuickRowView -> views.shortcuts.forEach { (key, slot) ->
        slot.round(palette.surface, 16, ripple = true)
        slot.icon.let {
          it.round(palette.secondaryContainer, 18)
          it.setTextColor(palette.onSecondaryContainer)
        }
        slot.label.setTextColor(palette.text)
        slot.setClickAction(key) { onRowClick?.invoke(Row(key), false) }
      }
      is SortRowView  -> views.run {
        heading.showLabel(row.title, palette.text)
        order.setTextColor(palette.actionIcon)
        choice.showLabel(row.detail, palette.primary)
      }
      is BookRowView  -> views.run {
        val book = requireNotNull(row.book)
        val checked = row.checked ?: false
        cover.let {
          it.elevation = if (palette.eink) { 0f } else { 1.dpf }
          it.bind(scope, book, placeholder(row), !palette.eink)
        }
        setBackgroundColor(if (checked) { palette.secondaryContainer } else { palette.surface })
        divider.setBackgroundColor(palette.outlineVariant)
        isActivated = checked
        setOnLongClickListener {
          val listener = onRowClick ?: return@setOnLongClickListener false
          listener(row, true)
          true
        }
        label.showLabel(row.title, if (checked) { palette.onSecondaryContainer } else { palette.text })
        author.showLabel(book.displayAuthor(context), palette.muted)
        separator.setTextColor(palette.muted)
        format.showLabel(book.formatName(context), palette.muted)
        detail.let {
          it.isVisible = row.detail.isNotEmpty()
          it.showLabel(row.detail, palette.muted)
        }
        percent.showLabel(context.getString(R.string.unit_percent, book.progress), palette.muted)
        meter.showProgress(book.progress)
        dragHandle.let {
          it.isVisible = row.draggable
          it.setTextColor(palette.muted)
        }
      }
      else            -> super.bind(holder, row)
    }
  }

  private companion object {
    const val BOOK = 1
    const val HERO = 2
    const val QUICK = 3
    const val SORT = 4
  }
}
