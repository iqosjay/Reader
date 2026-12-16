package com.roy.android.reader.modules.library

import android.os.Bundle
import com.roy.android.reader.database.Book

class GroupBooksViewModel : BookListViewModel() {
  override fun accepts(book: Book, args: Bundle) = !book.archived && args.getString("group") == book.category
}
