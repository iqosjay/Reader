package com.roy.android.reader.common

import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

abstract class BaseListAdapter<T, VH : RecyclerView.ViewHolder> : RecyclerView.Adapter<VH>() {
  private val items = mutableListOf<T>()
  override fun getItemCount() = items.size
  protected fun item(index: Int) = items[index]
  protected abstract fun key(data: T): String

  fun removeItem(position: Int) {
    if (position in items.indices) {
      items.removeAt(position)
      notifyItemRemoved(position)
    }
  }

  fun updateItems(next: List<T>) {
    val keys = next.mapTo(hashSetOf()) { key(it) }
    for (index in items.indices.reversed()) {
      if (key(items[index]) !in keys) {
        removeItem(index)
      }
    }
    val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
      override fun getOldListSize() = items.size
      override fun getNewListSize() = next.size
      override fun areItemsTheSame(old: Int, new: Int) = key(items[old]) == key(next[new])
      override fun areContentsTheSame(old: Int, new: Int) = items[old] == next[new]
    }, false)
    items.clear()
    items.addAll(next)
    diff.dispatchUpdatesTo(this)
  }
}
