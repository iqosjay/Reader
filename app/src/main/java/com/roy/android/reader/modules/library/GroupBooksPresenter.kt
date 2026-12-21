package com.roy.android.reader.modules.library

import android.os.Bundle
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.database.Book

class GroupBooksPresenter : BookListPresenter() {
  override fun accepts(book: Book, args: Bundle) = !book.archived && args.getString(PageArgs.GROUP) == book.category
}
