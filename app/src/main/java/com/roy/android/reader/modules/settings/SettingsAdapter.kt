package com.roy.android.reader.modules.settings

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.TypefaceCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.ItemRowView
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.isHeader
import com.roy.android.reader.modules.library.rowText
import com.roy.android.reader.theme.Typography
import kotlinx.coroutines.CoroutineScope

class SettingsAdapter(
  scope: CoroutineScope,
  click: (Row, Boolean) -> Unit,
  private val withIcons: Boolean
) : RowAdapter(scope, click) {
  private companion object {
    const val CATEGORY = 1
    const val PREFERENCE = 2
  }

  override fun getItemViewType(position: Int) = if (item(position).isHeader) { CATEGORY } else { PREFERENCE }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    if (CATEGORY == viewType) {
      val category = CategoryView(parent.context)
      val start = if (withIcons) { 72.dpi } else { 16.dpi }
      category.label.setPaddingRelative(start, 16.dpi, 16.dpi, 8.dpi)
      return Holder(category)
    }
    val preference = ItemRowView(parent.context)
    preference.icon.let {
      it.includeFontPadding = false
      it.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24.dpf)
      it.updateLayoutParams<LinearLayout.LayoutParams> {
        width = 24.dpi
        height = 24.dpi
        marginEnd = 32.dpi
      }
    }
    return Holder(preference)
  }

  override fun bind(holder: Holder, row: Row) {
    val view = holder.itemView
    if (view is CategoryView) {
      view.label.showLabel(row.title, palette.actionText)
      view.divider.let {
        it.isVisible = 0 < holder.bindingAdapterPosition
        it.setBackgroundColor(ColorUtils.setAlphaComponent(palette.text, 30))
      }
      return
    }
    super.bind(holder, row)
    view.minimumHeight = if (row.detail.isBlank()) { 56.dpi } else { 72.dpi }
  }

  private class CategoryView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val divider = View(context)
    val label = context.rowText(R.id.label, 14).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      this.minHeight = 48.dpi
      this.typeface = TypefaceCompat.create(context, Typography.regular(context), 500, false)
      ViewCompat.setAccessibilityHeading(this, true)
    }

    init {
      layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
      orientation = VERTICAL
      addView(divider, LayoutParams(MATCH_PARENT, 1.dpi).apply { this.topMargin = 8.dpi })
      addView(label, MATCH_PARENT, WRAP_CONTENT)
    }
  }
}
