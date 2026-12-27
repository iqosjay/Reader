package com.roy.android.reader.modules.library

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.content.res.use
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as Material
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textview.MaterialTextView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.widgets.BookCover
import com.roy.android.reader.theme.R as ThemeR

internal fun Context.rowRipple() = obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.selectableItemBackground)).use { it.getDrawable(0) }

internal fun Context.rowText(
  viewId: Int,
  sp: Int,
  bold: Boolean = false,
  lines: Int = 0,
  compact: Boolean = false
) = MaterialTextView(this).apply {
  this.id = viewId
  this.textSize = sp.toFloat()
  this.includeFontPadding = !compact
  if (bold) {
    this.setTypeface(this.typeface, Typeface.BOLD)
  }
  if (0 < lines) {
    this.maxLines = lines
    this.ellipsize = TextUtils.TruncateAt.END
  }
}

internal fun Context.rowIcon(viewId: Int, glyph: Int = 0) = TextView(this, null, 0, R.style.Icon).apply {
  this.id = viewId
  this.typeface = ResourcesCompat.getFont(context, ThemeR.font.material_icons)
  this.includeFontPadding = false
  this.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24.dpf)
  this.isClickable = false
  this.isFocusable = false
  this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  this.background = null
  if (0 != glyph) {
    this.setText(glyph)
  }
}

internal fun Context.rowCheckBox() = MaterialCheckBox(this).apply {
  this.id = R.id.check_box
  this.gravity = Gravity.CENTER
  this.visibility = View.GONE
  this.isClickable = false
  this.isFocusable = false
  this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  this.isSaveEnabled = false
}

internal fun Context.bookCover(raised: Int) = BookCover(this).apply {
  this.id = R.id.cover
  this.elevation = raised.dpf
  this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
}

internal fun Context.bookMeter() = LinearProgressIndicator(this).apply {
  this.trackThickness = 4.dpi
  this.trackCornerRadius = 2.dpi
  this.id = R.id.meter
  this.max = 100
}

internal fun Context.bookSeparator() = rowText(R.id.separator, 14, compact = true).apply {
  this.setText(R.string.book_separator)
  this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  this.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
    this.marginStart = 6.dpi
    this.marginEnd = 6.dpi
  }
}

internal fun Context.cardIllustration(image: Int) = ImageView(this).apply {
  this.id = R.id.illustration
  this.scaleType = ImageView.ScaleType.FIT_XY
  this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  this.setImageResource(image)
}

internal fun Context.cardAction() = rowText(R.id.action, 14).apply {
  this.gravity = Gravity.CENTER
  this.setTextAppearance(Material.style.TextAppearance_Material3_LabelLarge)
  this.minHeight = 40.dpi
  this.setPaddingRelative(20.dpi, 8.dpi, 20.dpi, 8.dpi)
}

internal class ItemRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val icon = context.rowIcon(R.id.icon)
  val label = context.rowText(R.id.label, 16)
  val detail = context.rowText(R.id.detail, 14, lines = 4)
  val selectedMark = ImageView(context).apply {
    this.id = R.id.selected_mark
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    this.visibility = GONE
    this.setImageResource(R.drawable.ic_palette_check)
  }
  val checkBox = context.rowCheckBox()

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    orientation = HORIZONTAL
    minimumHeight = 56.dpi
    gravity = Gravity.CENTER_VERTICAL
    foreground = context.rowRipple()
    setPaddingRelative(16.dpi, 0, 16.dpi, 0)
    addView(icon, LayoutParams(40.dpi, 40.dpi).apply {
      this.marginEnd = 16.dpi
    })
    val labels = LinearLayout(context).apply {
      this.orientation = VERTICAL
      this.setPadding(0, 12.dpi, 0, 12.dpi)
      this.addView(label, MATCH_PARENT, WRAP_CONTENT)
      this.addView(detail, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        this.topMargin = 4.dpi
      })
    }
    addView(labels, LayoutParams(0, WRAP_CONTENT, 1f))
    addView(selectedMark, LayoutParams(24.dpi, 24.dpi).apply {
      this.marginStart = 12.dpi
    })
    addView(checkBox, LayoutParams(32.dpi, 48.dpi).apply {
      this.marginStart = 8.dpi
    })
  }
}
