package com.roy.android.reader.modules.notes

import android.text.TextUtils
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.modules.library.ItemRowView
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import kotlinx.coroutines.CoroutineScope

class NotesAdapter(scope: CoroutineScope, click: (Row, Boolean) -> Unit) : RowAdapter(scope, click) {
  override fun getItemViewType(position: Int) = if (item(position).key.startsWith(MARK_ROW_PREFIX)) { MARK } else { super.getItemViewType(position) }

  fun markId(holder: RecyclerView.ViewHolder): String? {
    val position = holder.bindingAdapterPosition
    if (this !== holder.bindingAdapter || position !in 0 until itemCount) {
      return null
    }
    return item(position).key.takeIf { it.startsWith(MARK_ROW_PREFIX) }?.removePrefix(MARK_ROW_PREFIX)
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val holder = super.onCreateViewHolder(parent, viewType)
    if (MARK == viewType) {
      (holder.itemView as ItemRowView).run {
        label.let {
          it.maxLines = 1
          it.ellipsize = TextUtils.TruncateAt.END
        }
        detail.maxLines = 3
      }
    }
    return holder
  }

  private companion object {
    const val MARK = 1
  }
}
