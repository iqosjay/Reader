package com.roy.android.reader.modules.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.theme.Palette

class ThemePaletteAdapter(private val select: (Int, View) -> Unit) : BaseListAdapter<ThemePaletteEntry, ThemePaletteAdapter.Holder>() {
  class Holder(view: View) : RecyclerView.ViewHolder(view)

  private var selected = RecyclerView.NO_POSITION
  private var foreground = 0

  override fun key(data: ThemePaletteEntry) = data.color?.toString() ?: data.label

  fun isHeading(position: Int) = null == item(position).color

  override fun getItemViewType(position: Int) = if (isHeading(position)) { FAMILY } else { SWATCH }

  fun updateSelection(index: Int, text: Int) {
    if (foreground != text) {
      foreground = text
      for (position in 0 until itemCount) {
        if (isHeading(position)) {
          notifyItemChanged(position)
        }
      }
    }
    if (selected != index) {
      val previous = selected
      selected = index
      if (0 <= previous) {
        notifyItemChanged(previous)
      }
      if (0 <= index) {
        notifyItemChanged(index)
      }
    }
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val context = parent.context
    val row = if (FAMILY == viewType) {
      TextView(context).apply {
        this.gravity = Gravity.BOTTOM
        this.minHeight = 40.dpi
        this.setPadding(8.dpi, 0, 8.dpi, 4.dpi)
        val appearance = TypedValue()
        if (context.theme.resolveAttribute(com.google.android.material.R.attr.textAppearanceSubtitle2, appearance, true)) {
          this.setTextAppearance(appearance.resourceId)
        }
        ViewCompat.setAccessibilityHeading(this, true)
      }
    } else {
      SwatchView(context)
    }
    row.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    return Holder(row)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val entry = item(position)
    when (val row = holder.itemView) {
      is TextView   -> row.let {
        it.text = entry.label
        it.setTextColor(foreground)
      }
      is SwatchView -> {
        val color = entry.color ?: return
        row.let { itemView ->
          itemView.bind(entry.label, color, selected == position)
          itemView.setClickAction(key(entry)) { select(color, it) }
        }
      }
    }
  }

  internal fun addPreviewMarks(layer: FrameLayout, list: RecyclerView, index: Int): View? {
    if (selected == index) {
      return null
    }
    // Clip partially scrolled marks at the list edges, just like their actual cells.
    val viewport = FrameLayout(list.context)
    fun mark(position: Int, checked: Boolean): View? {
      if (position !in 0 until itemCount) {
        return null
      }
      val row = list.findViewHolderForAdapterPosition(position)?.itemView as? SwatchView ?: return null
      val color = item(position).color ?: return null
      return row.addPreviewMark(viewport, color, checked)
    }
    mark(selected, false)
    val check = mark(index, true)
    if (0 < viewport.childCount) {
      layer.addView(viewport, previewBounds(list.left, list.top, list.width, list.height))
    }
    return check
  }

  private class SwatchView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : FrameLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val circle = ImageView(context).apply {
      this.id = R.id.swatch_circle
      this.isDuplicateParentStateEnabled = true
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      val padding = 15.dpi
      this.setPadding(padding, padding, padding, padding)
    }

    init {
      isClickable = true
      isFocusable = true
      minimumHeight = 68.dpi
      addView(circle, LayoutParams(56.dpi, 56.dpi, Gravity.CENTER))
    }

    fun addPreviewMark(viewport: FrameLayout, color: Int, checked: Boolean): View {
      // Only the padded icon changes. Cover the old check with the swatch's solid interior.
      val mark = ImageView(context).apply {
        if (checked) {
          this.setImageResource(R.drawable.ic_palette_check)
          this.setColorFilter(Palette.onSwatch(color))
        } else {
          this.setBackgroundColor(color)
        }
      }
      val bounds = circle.run {
        previewBounds(
          this@SwatchView.left + left + paddingLeft,
          this@SwatchView.top + top + paddingTop,
          width - paddingLeft - paddingRight,
          height - paddingTop - paddingBottom
        )
      }
      viewport.addView(mark, bounds)
      return mark
    }

    fun bind(label: String, color: Int, checked: Boolean) {
      val ink = Palette.onSwatch(color)
      val fill = GradientDrawable().apply {
        this.shape = GradientDrawable.OVAL
        this.setColor(color)
        this.setStroke(1.dpi.coerceAtLeast(1), ColorUtils.setAlphaComponent(ink, 76))
      }
      circle.let {
        it.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 40)), fill, null)
        it.setImageResource(if (checked) { R.drawable.ic_palette_check } else { 0 })
        it.setColorFilter(ink)
      }
      isSelected = checked
      contentDescription = label
      TooltipCompat.setTooltipText(this, label)
    }
  }

  private companion object {
    const val FAMILY = 0
    const val SWATCH = 1
  }
}
