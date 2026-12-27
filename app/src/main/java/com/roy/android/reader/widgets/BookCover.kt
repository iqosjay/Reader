package com.roy.android.reader.widgets

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.database.Book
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

  private val initial = TextView(context).apply {
    this.id = R.id.initial
    this.gravity = Gravity.CENTER
    this.textSize = 24f
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    this.setTypeface(this.typeface, Typeface.BOLD)
  }
  private val photo = ImageView(context).apply {
    this.id = R.id.photo
    this.scaleType = ImageView.ScaleType.CENTER_CROP
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }
  private var request: Job? = null
  private var key: String? = null

  init {
    val hills = ImageView(context).apply {
      this.scaleType = ImageView.ScaleType.FIT_XY
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      this.setImageResource(R.drawable.hills)
    }
    addView(hills, MATCH_PARENT, MATCH_PARENT)
    addView(initial, MATCH_PARENT, MATCH_PARENT)
    addView(photo, MATCH_PARENT, MATCH_PARENT)
    addView(View(context).apply { this.setBackgroundColor(0x20000000) }, 4.dpi, MATCH_PARENT)
  }

  internal fun represents(bookId: String) = key?.startsWith(keyPrefix(bookId)) ?: false
  internal val readyForSnapshot get() = request?.isCompleted ?: false

  fun bind(scope: CoroutineScope, book: Book, tone: Int, shared: Boolean, ready: (() -> Unit)? = null) {
    transitionName = if (shared) { nameFor(book.id) } else { null }
    round(tone, 4)
    initial.let {
      it.text = if (book.title.isEmpty()) {
        ""
      } else {
        book.title.substring(0, Character.offsetByCodePoints(book.title, 0, 1))
      }
      it.setTextColor(Palette.contrast(tone))
    }
    val next = keyPrefix(book.id) + book.coverRevision
    if (key == next && readyForSnapshot) {
      ready?.invoke()
      return
    }
    request?.cancel()
    key = next
    photo.setImageDrawable(null)
    val repository = context.repo
    request = scope.launch {
      val bitmap = withContext(Dispatchers.IO) { sampled(repository.cover(book), 360, 540) }
      if (next == key) {
        photo.setImageBitmap(bitmap)
        ready?.invoke()
      }
    }
  }

  fun clear() {
    request?.cancel()
    request = null
    key = null
    transitionName = null
    photo.setImageDrawable(null)
  }

  companion object {
    private const val TRANSITION_PREFIX = "cover_"

    private fun keyPrefix(id: String) = "$id:"
    fun nameFor(id: String) = TRANSITION_PREFIX + id
  }
}
