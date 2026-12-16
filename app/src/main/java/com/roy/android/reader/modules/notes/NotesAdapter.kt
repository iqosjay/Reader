package com.roy.android.reader.modules.notes

import android.text.TextUtils
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.databinding.RowItemBinding
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import kotlinx.coroutines.CoroutineScope

class NotesAdapter(scope: CoroutineScope, click: (Row, Boolean) -> Unit) : RowAdapter(scope, click) {
  override fun getItemViewType(position: Int) = if (item(position).key.startsWith("mark:")) R.layout.row_item else super.getItemViewType(position)

  fun markId(holder: RecyclerView.ViewHolder): String? {
    val position = holder.bindingAdapterPosition
    if (this !== holder.bindingAdapter || position !in 0 until itemCount) {
      return null
    }
    return item(position).key.takeIf { it.startsWith("mark:") }?.substringAfter(':')
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val holder = super.onCreateViewHolder(parent, viewType)
    if (R.layout.row_item == viewType) {
      (holder.views as RowItemBinding).run {
        label.let {
          it.maxLines = 1
          it.ellipsize = TextUtils.TruncateAt.END
        }
        detail.maxLines = 3
      }
    }
    return holder
  }
}
