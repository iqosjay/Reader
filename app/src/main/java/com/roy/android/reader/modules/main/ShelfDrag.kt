package com.roy.android.reader.modules.main

import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.modules.library.BookListAdapter

internal class ShelfDrag(
  private val list: RecyclerView,
  private val adapter: BookListAdapter
) : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
  var canReorder: (() -> Boolean)? = null
  var onOrderChanged: ((List<String>) -> Unit)? = null
  var onDragChanged: ((Boolean) -> Unit)? = null

  private val helper = ItemTouchHelper(this)
  private var dragged: RecyclerView.ViewHolder? = null
  private var origin = RecyclerView.NO_POSITION

  init {
    helper.attachToRecyclerView(list)
    adapter.let {
      it.onDragStart = { holder ->
        if (null == dragged && canMove(holder)) {
          helper.startDrag(holder)
        }
      }
      it.onMoveBook = ::moveOneStep
    }
  }

  override fun isLongPressDragEnabled() = false
  override fun isItemViewSwipeEnabled() = false
  override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

  private fun canMove(holder: RecyclerView.ViewHolder) =
    (canReorder?.invoke() ?: false) && !list.isComputingLayout && holder.itemView.parent === list && adapter.canDrag(holder.bindingAdapterPosition)

  override fun getDragDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
    return if (canMove(viewHolder)) { super.getDragDirs(recyclerView, viewHolder) } else { 0 }
  }

  override fun canDropOver(recyclerView: RecyclerView, current: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) =
    current === dragged && canMove(current) && canMove(target)

  override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
    return canDropOver(recyclerView, viewHolder, target) && adapter.moveBook(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
  }

  override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
    super.onSelectedChanged(viewHolder, actionState)
    if (ItemTouchHelper.ACTION_STATE_DRAG == actionState && null != viewHolder && canMove(viewHolder)) {
      dragged = viewHolder
      onDragChanged?.invoke(true)
      origin = viewHolder.bindingAdapterPosition
    } else if (ItemTouchHelper.ACTION_STATE_IDLE == actionState) {
      val holder = dragged ?: return
      dragged = null
      onDragChanged?.invoke(false)
      if (origin != holder.bindingAdapterPosition && canMove(holder)) {
        onOrderChanged?.invoke(adapter.shelfIds())
      }
    }
  }

  private fun moveOneStep(holder: RecyclerView.ViewHolder, step: Int): Boolean {
    if (null != dragged || !canMove(holder) || (1 != step && -1 != step)) {
      return false
    }
    val from = holder.bindingAdapterPosition
    val to = from + step
    if (!adapter.canDrag(to) || !adapter.moveBook(from, to)) {
      return false
    }
    onOrderChanged?.invoke(adapter.shelfIds())
    list.scrollToPosition(to)
    return true
  }

  fun cancel() {
    val holder = dragged ?: return
    if (!list.isComputingLayout) {
      adapter.moveBook(holder.bindingAdapterPosition, origin)
    }
    stopDrag()
  }

  fun rowsChanged() {
    // An import or a new filter already replaced the preview with authoritative rows.
    stopDrag()
  }

  private fun stopDrag() {
    if (null == dragged) {
      return
    }
    dragged = null
    onDragChanged?.invoke(false)
    // End ItemTouchHelper's selection and edge auto-scroll before detaching the list.
    list.run {
      requestDisallowInterceptTouchEvent(true)
      requestDisallowInterceptTouchEvent(false)
    }
  }

  fun release() {
    stopDrag()
    adapter.let {
      it.onDragStart = null
      it.onMoveBook = null
    }
    helper.attachToRecyclerView(null)
  }
}
