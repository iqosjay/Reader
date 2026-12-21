package com.roy.android.reader.modules.detail

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Line
import android.widget.Space
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet.PARENT_ID
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.bookCover
import com.roy.android.reader.modules.library.bookMeter
import com.roy.android.reader.modules.library.bookSeparator
import com.roy.android.reader.modules.library.rowText

internal class BookDetailRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : ConstraintLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val cover = context.bookCover(4)
  val title = context.rowText(R.id.title, 20, bold = true, lines = 1, compact = true)
  val author = context.rowText(R.id.author, 16, lines = 1, compact = true)
  val format = context.rowText(R.id.format, 14, compact = true)
  val separator = context.bookSeparator()
  val file = context.rowText(R.id.file, 14, compact = true)
  val fileRow = LinearLayout(context).apply {
    this.id = R.id.file_row
    this.addView(format, WRAP_CONTENT, WRAP_CONTENT)
    this.addView(separator)
    this.addView(file, Line(0, WRAP_CONTENT, 1f))
  }
  val count = context.rowText(R.id.count, 14, compact = true)
  val meter = context.bookMeter()
  val progress = context.rowText(R.id.progress, 12, compact = true)
  val bookSummary = LinearLayout(context).apply {
    this.id = R.id.book_summary
    this.minimumHeight = 156.dpi
    this.orientation = LinearLayout.VERTICAL
    this.addView(title, MATCH_PARENT, WRAP_CONTENT)
    this.addView(author, line(2))
    this.addView(Space(context), Line(MATCH_PARENT, 0, 1f))
    this.addView(fileRow, line(4))
    this.addView(count, line(2))
    this.addView(Space(context), Line(MATCH_PARENT, 0, 1f))
    this.addView(meter, line(4, 4.dpi))
    this.addView(progress, line(4))
  }

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    val inset = 20.dpi
    setPadding(inset, inset, inset, inset)
    addView(cover, LayoutParams(104.dpi, 156.dpi).apply {
      this.startToStart = PARENT_ID
      this.topToTop = PARENT_ID
    })
    addView(bookSummary, LayoutParams(0, WRAP_CONTENT).apply {
      this.marginStart = inset
      this.startToEnd = R.id.cover
      this.endToEnd = PARENT_ID
      this.topToTop = PARENT_ID
      this.bottomToBottom = PARENT_ID
    })
  }

  private fun line(inset: Int, height: Int = WRAP_CONTENT) = Line(MATCH_PARENT, height).apply {
    this.topMargin = inset.dpi
  }
}
