package com.roy.android.reader.modules.detail

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.importing.chooseEncoding
import com.roy.android.reader.modules.importing.choosePattern
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.library.confirmDeletion
import com.roy.android.reader.modules.library.groupName
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ContentsActivity
import com.roy.android.reader.modules.reading.SearchActivity
import com.roy.android.reader.util.ACCEPT
import com.roy.android.reader.util.confirm

class BookDetailActivity(private val bookId: String) : RowsActivity<BookDetailPresenter>(bookArgs(bookId)) {
  override fun createPresenter() = BookDetailPresenter()
  override val heading = R.string.book_details
  private var current: Book? = null
  private var savedItemAnimator: RecyclerView.ItemAnimator? = null
  private val opening by lazy { BookOpening(this, panel.list) }
  private val cover by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { presenter.changeCover(bookId, it) }
  }

  override fun createAdapter() = BookDetailAdapter(viewLifecycleOwner.lifecycleScope).apply {
    this.onCoverReady = ::coverReady
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    if (null == savedInstanceState && !sharedElementKey.isNullOrBlank() && !repo.options.value.flag(PreferenceKeys.E_INK)) {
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
      if (!repo.options.value.flag(PreferenceKeys.E_INK)) {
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

  override fun onViewDestroyed() {
    opening.cancel()
    super.onViewDestroyed()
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
      DetailRowKeys.READ     -> opening.open(bookId)
      DetailRowKeys.CONTENTS -> presentActivity(ContentsActivity(bookId, book.chapter))
      DetailRowKeys.SEARCH   -> presentActivity(SearchActivity(bookId))
      DetailRowKeys.NOTES    -> presentActivity(NotesActivity(bookId))
      DetailRowKeys.COVER    -> cover.launch(arrayOf(MimeTypes.IMAGE))
      DetailRowKeys.GROUP    -> host.groupName(book.category)?.let { presenter.changeGroup(listOf(bookId), it) }
      DetailRowKeys.RENAME   -> {
        val editor = EditBookDialog.Builder(host, book).build()
        if (ACCEPT == editor.await()) {
          presenter.rename(bookId, editor.title, editor.author)
        }
      }
      DetailRowKeys.REINDEX  -> {
        val encoding = host.chooseEncoding(book.encoding, viewLifecycleOwner) ?: return
        val pattern = host.choosePattern(book.pattern) ?: return
        if (host.confirm(getString(R.string.parse_again), getString(R.string.parse_confirm))) {
          presenter.reindex(book, encoding, pattern)
        }
      }
      DetailRowKeys.ARCHIVE  -> {
        presenter.archiveBooks(listOf(bookId), !book.archived)
        finish()
      }
      DetailRowKeys.DELETE   -> if (host.confirmDeletion(1) && presenter.deleteBooks(listOf(bookId))) {
        finish()
      }
    }
  }
}
