package com.roy.android.reader.modules.detail

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.importing.chooseEncoding
import com.roy.android.reader.modules.importing.choosePattern
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.library.archiveBooks
import com.roy.android.reader.modules.library.changeGroup
import com.roy.android.reader.modules.library.deleteBooks
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ContentsActivity
import com.roy.android.reader.modules.reading.SearchActivity
import com.roy.android.reader.repo
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BookDetailActivity : RowsActivity<BookDetailViewModel>() {
  override val model = BookDetailViewModel::class.java
  override val heading = R.string.book_details
  private var current: Book? = null
  private val opening = BookOpening(this) { panel.list }
  private var timeout: Job? = null
  private val cover = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, bookId) }
  }

  override fun createAdapter() = BookDetailAdapter(lifecycleScope, ::select, ::coverReady)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (!args.getBoolean("shared") || repo.options.value.flag("eink")) {
      return
    }
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
      override fun handleOnBackPressed() {
        releaseTransition()
        finishAfterTransition()
      }
    })
    if (null == savedInstanceState) {
      postponeEnterTransition()
      timeout = lifecycleScope.launch {
        delay(600.milliseconds)
        releaseTransition()
      }
    }
  }

  private fun coverReady() {
    if (null != timeout) {
      panel.list.doOnPreDraw { releaseTransition() }
    }
  }

  private fun releaseTransition() {
    val pending = timeout ?: return
    timeout = null
    pending.cancel()
    if (!isDestroyed && !isFinishing) {
      startPostponedEnterTransition()
    }
  }

  override fun onRows(rows: List<Row>) {
    current = rows.firstOrNull()?.book
    if (rows.isEmpty()) {
      releaseTransition()
      finish()
    }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    val book = current ?: return
    when (row.key) {
      "read"     -> opening.open(bookId)
      "toc"      -> startActivity(Intent(this, ContentsActivity::class.java).putExtra("book", bookId).putExtra("chapter", book.chapter))
      "search"   -> startActivity(Intent(this, SearchActivity::class.java).putExtra("book", bookId))
      "notes"    -> startActivity(Intent(this, NotesActivity::class.java).putExtra("book", bookId))
      "cover"    -> cover.launch(arrayOf("image/*"))
      "category" -> changeGroup(listOf(bookId), book.category)
      "rename"   -> {
        val name = input(getString(R.string.book_title), book.title)?.takeIf { it.isNotBlank() } ?: return
        val author = input(getString(R.string.author), book.author) ?: return
        repo.db.rename(bookId, name, author)
      }
      "reindex"  -> {
        val encoding = chooseEncoding(book.encoding) ?: return
        val pattern = choosePattern(book.pattern) ?: return
        if (confirm(getString(R.string.parse_again), getString(R.string.parse_confirm))) {
          repo.reindex(book, encoding, pattern)
        }
      }
      "remove"   -> {
        archiveBooks(listOf(bookId), !book.archived)
        finish()
      }
      "delete"   -> if (deleteBooks(listOf(bookId))) {
        finish()
      }
    }
  }
}
