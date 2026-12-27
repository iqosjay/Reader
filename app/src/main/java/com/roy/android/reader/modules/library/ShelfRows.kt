package com.roy.android.reader.modules.library

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Line
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as Material
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi

internal object ShelfRowKeys {
  const val HERO = "hero"
  const val QUICK = "quick"
  const val HISTORY = "history"
  const val NOTES = "notes"
  const val STATISTICS = "stats"
  const val GROUPS = "groups"
  const val BATCH = "batch"
  const val CANCEL = "cancel"
  const val BOOK_PREFIX = "book:"
}

internal class HeroRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val illustration = context.cardIllustration(R.drawable.ink_mountains)
  val cover = context.bookCover(4)
  val eyebrow = context.rowText(R.id.eyebrow, 12).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_LabelMedium)
  }
  val headline = context.rowText(R.id.headline, 22, lines = 2, compact = true).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_TitleLarge)
  }
  val author = context.rowText(R.id.author, 14, lines = 1, compact = true).apply {
    this.visibility = GONE
  }
  val chapter = context.rowText(R.id.chapter, 14, lines = 1, compact = true)
  val action = context.cardAction()

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
      this.marginStart = 16.dpi
      this.marginEnd = 16.dpi
      this.topMargin = 16.dpi
      this.bottomMargin = 8.dpi
    }
    elevation = 1.dpf
    foreground = context.rowRipple()
    addView(illustration, MATCH_PARENT, MATCH_PARENT)
    val labels = LinearLayout(context).apply {
      this.orientation = LinearLayout.VERTICAL
      this.addView(eyebrow, WRAP_CONTENT, WRAP_CONTENT)
      this.addView(headline, line(8))
      this.addView(author, line(4))
      this.addView(chapter, line(4))
      this.addView(action, line(16, WRAP_CONTENT))
    }
    val body = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      val inset = 20.dpi
      this.setPadding(inset, inset, inset, inset)
      this.addView(cover, Line(88.dpi, 132.dpi).apply {
        this.marginEnd = 20.dpi
      })
      this.addView(labels, Line(0, WRAP_CONTENT, 1f))
    }
    addView(body, MATCH_PARENT, WRAP_CONTENT)
  }

  private fun line(inset: Int, width: Int = MATCH_PARENT) = Line(width, WRAP_CONTENT).apply {
    this.topMargin = inset.dpi
  }
}

internal class QuickRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  class Shortcut(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val icon = context.rowIcon(View.NO_ID)
    val label = context.rowText(View.NO_ID, 12).apply {
      this.gravity = Gravity.CENTER
      this.setTextAppearance(Material.style.TextAppearance_Material3_LabelMedium)
    }

    init {
      orientation = VERTICAL
      gravity = Gravity.CENTER
      isFocusable = true
      setPadding(0, 12.dpi, 0, 8.dpi)
      addView(icon, 56.dpi, 36.dpi)
      addView(label, Line(WRAP_CONTENT, WRAP_CONTENT).apply { this.topMargin = 6.dpi })
    }
  }

  private fun shortcut(viewId: Int, glyph: Int, title: Int) = Shortcut(context).apply {
    this.id = viewId
    this.icon.setText(glyph)
    this.label.setText(title)
  }

  val shortcuts = listOf(
    ShelfRowKeys.HISTORY to shortcut(R.id.quick0, R.string.icon_history, R.string.short_history),
    ShelfRowKeys.NOTES to shortcut(R.id.quick1, R.string.icon_notes, R.string.notes),
    ShelfRowKeys.STATISTICS to shortcut(R.id.quick2, R.string.icon_stats, R.string.short_stats),
    ShelfRowKeys.GROUPS to shortcut(R.id.quick3, R.string.icon_folder, R.string.short_groups)
  )

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    setPaddingRelative(8.dpi, 0, 8.dpi, 8.dpi)
    shortcuts.forEach { (_, button) -> addView(button, Line(0, WRAP_CONTENT, 1f)) }
  }
}

internal class SortRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val heading = context.rowText(R.id.heading, 16).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_TitleMedium)
  }
  val order = context.rowIcon(R.id.order, R.string.icon_sort).apply { this.setTextSize(TypedValue.COMPLEX_UNIT_PX, 20.dpf) }
  val choice = context.rowText(R.id.choice, 14).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_LabelLarge)
  }

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    minimumHeight = 56.dpi
    gravity = Gravity.CENTER_VERTICAL
    background = context.rowRipple()
    setPaddingRelative(16.dpi, 0, 16.dpi, 0)
    addView(heading, Line(0, WRAP_CONTENT, 1f))
    addView(order, 32.dpi, 48.dpi)
    addView(choice, WRAP_CONTENT, WRAP_CONTENT)
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    // Reserve room for both labels when a long ordering name and large text coincide.
    val limit = MeasureSpec.getSize(widthMeasureSpec) * 2 / 5
    if (choice.maxWidth != limit) {
      choice.maxWidth = limit
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }
}
