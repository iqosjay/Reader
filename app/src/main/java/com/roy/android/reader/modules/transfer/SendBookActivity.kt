package com.roy.android.reader.modules.transfer

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.library.BookListAdapter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity

class SendBookActivity : RowsActivity<SendBookPresenter>() {
  override fun createPresenter() = SendBookPresenter()
  override val heading = R.string.direct_choose_book
  override val searchHint = R.string.find_books
  override val emptyState = EmptyState(R.string.direct_no_books)

  override fun createAdapter() = BookListAdapter(viewLifecycleOwner.lifecycleScope, ::select)

  override suspend fun perform(row: Row, long: Boolean) {
    val book = row.book ?: return
    // Long presses normally start batch selection and must not offer a book for transfer.
    if (!long) {
      finish(Bundle().apply { this.putString(PageArgs.BOOK, book.id) })
    }
  }
}
