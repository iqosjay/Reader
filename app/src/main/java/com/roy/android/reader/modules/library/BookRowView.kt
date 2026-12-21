package com.roy.android.reader.modules.library

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Line
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet.PARENT_ID
import androidx.core.content.res.use
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi

private const val COVER_RATIO = "W,2:3"

internal class BookRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : ConstraintLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val cover = context.bookCover(2)
  val label = context.rowText(R.id.label, 18, bold = true, lines = 1, compact = true)
  val author = context.rowText(R.id.author, 14, lines = 1, compact = true)
  val separator = context.bookSeparator()
  val format = context.rowText(R.id.format, 14, compact = true)
  val detail = context.rowText(R.id.detail, 12, lines = 1, compact = true).apply {
    this.visibility = GONE
  }
  val meter = context.bookMeter()
  val percent = context.rowText(R.id.percent, 12, compact = true).apply {
    this.minWidth = 44.dpi
    this.gravity = Gravity.END
  }
  val bookProgress = LinearLayout(context).apply {
    this.id = R.id.book_progress
    this.gravity = Gravity.CENTER_VERTICAL
    this.addView(meter, Line(0, 4.dpi, 1f))
    this.addView(percent, Line(WRAP_CONTENT, WRAP_CONTENT).apply {
      this.marginStart = 8.dpi
    })
  }
  val bookSummary = LinearLayout(context).apply {
    this.id = R.id.book_summary
    this.orientation = LinearLayout.VERTICAL
    this.minimumHeight = 84.dpi
    val byline = LinearLayout(context).apply {
      this.addView(author, Line(WRAP_CONTENT, WRAP_CONTENT, 1f))
      this.addView(separator)
      this.addView(format, WRAP_CONTENT, WRAP_CONTENT)
    }
    val metadata = LinearLayout(context).apply {
      this.orientation = LinearLayout.VERTICAL
      this.gravity = Gravity.CENTER_VERTICAL
      this.addView(byline, WRAP_CONTENT, WRAP_CONTENT)
      this.addView(detail, MATCH_PARENT, WRAP_CONTENT)
    }
    this.addView(label, MATCH_PARENT, WRAP_CONTENT)
    this.addView(metadata, Line(MATCH_PARENT, WRAP_CONTENT, 1f))
    this.addView(bookProgress, MATCH_PARENT, WRAP_CONTENT)
  }
  val dragHandle = context.rowIcon(R.id.drag_handle, R.string.icon_drag_handle).apply {
    this.visibility = GONE
    this.contentDescription = context.getString(R.string.drag_book)
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    this.isFocusable = true
  }
  val checkBox = context.rowCheckBox()
  private val actions = FrameLayout(context).apply {
    this.id = R.id.actions
    this.addView(dragHandle, 48.dpi, 48.dpi)
    this.addView(checkBox, FrameLayout.LayoutParams(32.dpi, 48.dpi).apply {
      this.marginStart = 8.dpi
      this.marginEnd = 8.dpi
    })
  }
  val divider = View(context).apply {
    this.id = R.id.divider
    this.background = context.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.colorControlNormal)).use { it.getDrawable(0) }
    this.alpha = .16f
  }

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    foreground = context.rowRipple()
    setPaddingRelative(16.dpi, 0, 4.dpi, 0)
    // The text block sets both edges. A larger system font grows the cover without stretching it.
    addView(cover, LayoutParams(0, 0).apply {
      this.dimensionRatio = COVER_RATIO
      this.startToStart = PARENT_ID
      this.topToTop = R.id.book_summary
      this.bottomToBottom = R.id.book_summary
    })
    addView(bookSummary, LayoutParams(0, WRAP_CONTENT).apply {
      this.marginStart = 16.dpi
      this.topMargin = 10.dpi
      this.marginEnd = 12.dpi
      this.startToEnd = R.id.cover
      this.endToStart = R.id.actions
      this.topToTop = PARENT_ID
    })
    addView(actions, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
      this.endToEnd = PARENT_ID
      this.topToTop = R.id.cover
      this.bottomToBottom = R.id.cover
    })
    addView(divider, LayoutParams(0, 1.dpi).apply {
      this.topMargin = 10.dpi
      this.startToStart = R.id.book_summary
      this.endToEnd = R.id.book_summary
      this.topToBottom = R.id.book_summary
    })
  }
}
