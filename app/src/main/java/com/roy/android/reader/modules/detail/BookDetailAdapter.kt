package com.roy.android.reader.modules.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import com.roy.android.reader.R
import com.roy.android.reader.databinding.RowBookDetailBinding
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
  override fun getItemViewType(position: Int) = if ("#book" == item(position).key) R.layout.row_book_detail else R.layout.row_item

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    if (R.layout.row_book_detail != viewType) {
      return super.onCreateViewHolder(parent, viewType)
    }
    return Holder(RowBookDetailBinding.inflate(LayoutInflater.from(parent.context), parent, false))
  }

  override fun bind(holder: Holder, row: Row) {
    val views = holder.views as? RowBookDetailBinding ?: return super.bind(holder, row)
    val book = requireNotNull(row.book)
    views.run {
      val context = root.context
      cover.bind(scope, book, placeholder(row), !palette.eink, ready)
      title.showLabel(book.title, palette.text)
      author.showLabel(book.displayAuthor(context), palette.muted)
      format.showLabel(book.formatName(context), palette.muted)
      separator.setTextColor(palette.muted)
      file.showLabel(row.detail, palette.muted)
      count.showLabel(context.getString(R.string.chapter_count, book.count), palette.muted)
      progress.showLabel(context.getString(R.string.progress_read, book.progress), palette.ink)
      meter.showProgress(book.progress)
      root.setBackgroundColor(palette.surface)
    }
  }
}
