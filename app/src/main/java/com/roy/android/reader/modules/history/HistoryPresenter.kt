package com.roy.android.reader.modules.history

import android.os.Bundle
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.library.BookListPresenter

class HistoryPresenter : BookListPresenter() {
  override val history = true

  override fun accepts(book: Book, args: Bundle) = !book.archived && 0 < book.updated
}
