package com.roy.android.reader.modules.detail

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.importing.chooseEncoding
import com.roy.android.reader.modules.importing.choosePattern
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.library.archiveBooks
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.library.changeGroup
import com.roy.android.reader.modules.library.deleteBooks
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ContentsActivity
import com.roy.android.reader.modules.reading.SearchActivity
import com.roy.android.reader.util.ACCEPT
import com.roy.android.reader.util.confirm

class BookDetailActivity : RowsActivity<BookDetailViewModel>() {
  override val modelClass = BookDetailViewModel::class.java
  override val heading = R.string.book_details
  private var current: Book? = null
  private var savedItemAnimator: RecyclerView.ItemAnimator? = null
  private val opening = BookOpening(this) { panel.list }
  private val cover by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, bookId) }
  }

  override fun createAdapter() = BookDetailAdapter(viewLifecycleOwner.lifecycleScope, ::select, ::coverReady)

  override fun onPageCreated(savedInstanceState: Bundle?) {
    super.onPageCreated(savedInstanceState)
    if (null == savedInstanceState && !sharedElementKey.isNullOrBlank() && !repo.options.value.flag("eink")) {
      // An asynchronously inserted row starts at alpha zero, hiding the cover from KTV's first lookup.
      panel.list.let {
        savedItemAnimator = it.itemAnimator
        it.itemAnimator = null
      }
      postponeEnterTransition()
    }
  }

  override fun onResume() {
    super.onResume()
    // KTV resumes the destination after the transition, including an interrupted entrance.
    savedItemAnimator?.let {
      if (!repo.options.value.flag("eink")) {
        panel.list.itemAnimator = it
      }
      savedItemAnimator = null
    }
  }

  private fun coverReady() {
    if (!isDestroyed && !isFinishing) {
      startPostponedEnterTransition()
    }
  }

  override fun onPageResult(result: Any) {
    opening.onPageResult(result)
  }

  override fun onPageDestroyed() {
    opening.cancel()
    super.onPageDestroyed()
  }

  override fun onRows(rows: List<Row>) {
    current = rows.firstOrNull()?.book
    if (rows.isEmpty()) {
      startPostponedEnterTransition()
      finish()
    }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    val book = current ?: return
    when (row.key) {
      "read"     -> opening.open(bookId)
      "toc"      -> push(ContentsActivity::class.java, bookArgs(bookId, book.chapter))
      "search"   -> push(SearchActivity::class.java, bookArgs(bookId))
      "notes"    -> push(NotesActivity::class.java, bookArgs(bookId))
      "cover"    -> cover.launch(arrayOf("image/*"))
      "category" -> host.changeGroup(listOf(bookId), book.category)
      "rename"   -> {
        val editor = EditBookDialog.Builder(host, book).build()
        if (ACCEPT == editor.await()) {
          repo.db.rename(bookId, editor.title, editor.author)
        }
      }
      "reindex"  -> {
        val encoding = host.chooseEncoding(book.encoding, viewLifecycleOwner) ?: return
        val pattern = host.choosePattern(book.pattern) ?: return
        if (host.confirm(getString(R.string.parse_again), getString(R.string.parse_confirm))) {
          repo.reindex(book, encoding, pattern)
        }
      }
      "remove"   -> {
        host.archiveBooks(listOf(bookId), !book.archived)
        finish()
      }
      "delete"   -> if (host.deleteBooks(listOf(bookId))) {
        finish()
      }
    }
  }
}
