package com.roy.android.reader.widgets

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import com.roy.android.reader.database.Book
import com.roy.android.reader.databinding.ViewBookCoverBinding
import com.roy.android.reader.modules.library.round
import com.roy.android.reader.reader.sampled
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookCover(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ViewBookCoverBinding.inflate(LayoutInflater.from(context), this, true)
  private var request: Job? = null
  private var key: String? = null

  internal fun represents(bookId: String) = key?.startsWith("$bookId:") ?: false
  internal val readyForSnapshot get() = request?.isCompleted ?: false

  fun bind(scope: CoroutineScope, book: Book, tone: Int, shared: Boolean, ready: () -> Unit = {}) {
    transitionName = if (shared) nameFor(book.id) else null
    round(tone, 4)
    views.initial.let {
      it.text = if (book.title.isEmpty()) "" else book.title.substring(0, Character.offsetByCodePoints(book.title, 0, 1))
      it.setTextColor(Palette.contrast(tone))
    }
    val next = "${book.id}:${book.coverRevision}"
    if (key == next && readyForSnapshot) {
      ready()
      return
    }
    request?.cancel()
    key = next
    views.photo.setImageDrawable(null)
    val repository = context.repo
    request = scope.launch {
      val bitmap = withContext(Dispatchers.IO) { sampled(repository.cover(book), 360, 540) }
      if (next == key) {
        views.photo.setImageBitmap(bitmap)
        ready()
      }
    }
  }

  fun clear() {
    request?.cancel()
    request = null
    key = null
    transitionName = null
    views.photo.setImageDrawable(null)
  }

  companion object {
    fun nameFor(id: String) = "cover_$id"
  }
}
