package com.roy.android.reader.modules.detail

import android.view.ViewGroup
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.displayAuthor
import com.roy.android.reader.modules.library.formatName
import kotlinx.coroutines.CoroutineScope

class BookDetailAdapter(
  scope: CoroutineScope,
  click: (Row, Boolean) -> Unit,
  private val ready: () -> Unit
) : RowAdapter(scope, click) {
  override fun getItemViewType(position: Int) = if (DetailRowKeys.HEADER == item(position).key) { DETAIL } else { 0 }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    if (DETAIL != viewType) {
      return super.onCreateViewHolder(parent, viewType)
    }
    return Holder(BookDetailRowView(parent.context))
  }

  override fun bind(holder: Holder, row: Row) {
    val views = holder.itemView as? BookDetailRowView ?: return super.bind(holder, row)
    val book = requireNotNull(row.book)
    views.run {
      cover.bind(scope, book, placeholder(row), !palette.eink, ready)
      title.showLabel(book.title, palette.text)
      author.showLabel(book.displayAuthor(context), palette.muted)
      format.showLabel(book.formatName(context), palette.muted)
      separator.setTextColor(palette.muted)
      file.showLabel(row.detail, palette.muted)
      count.showLabel(context.getString(R.string.chapter_count, book.count), palette.muted)
      progress.showLabel(context.getString(R.string.progress_read, book.progress), palette.ink)
      meter.showProgress(book.progress)
      setBackgroundColor(palette.surface)
    }
  }

  private companion object {
    const val DETAIL = 1
  }
}
