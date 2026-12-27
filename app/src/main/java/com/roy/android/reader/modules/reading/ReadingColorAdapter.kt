package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.StringRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.theme.Palette

private const val CUSTOM_COLOR_KEY = "custom"

internal enum class ReadingColor(@get:StringRes val label: Int, @get:StringRes val prompt: Int, val swatches: List<Int>) {
  // A horizontal GridLayoutManager fills each column top to bottom, starting with the custom entry.
  INK(R.string.reader_ink, R.string.input_ink, listOf(
    0xffffff,
    0x302f29, 0xe5ded6, 0x3b3d3a, 0xddcbc5, 0x93948f, 0xe0e4d5, 0x333333, 0xd3e2d5,
    0x64717a, 0xb9d2ce, 0x354131, 0xc3c3c3, 0x463938, 0x909090, 0x484036, 0x676767,
    0x263238, 0xd6dfeb, 0x000000, 0xf6e6ca, 0x162d4d, 0xe8edf6
  )),
  PAPER(R.string.reader_paper, R.string.input_paper, listOf(
    0xffffff,
    0xf7f2e7, 0xc3c3c3, 0xf6e7ca, 0xded5c9, 0x3b3331, 0xc7bdb0, 0xdeeada, 0xcecebc,
    0x031a24, 0xbccdc0, 0x806768, 0xb5bc9c, 0x807565, 0xb59f97, 0x5e5f61, 0x658182,
    0x203218, 0xe3e9f1, 0x232629, 0xf8efec, 0x000000, 0xe3f4ec
  ))
}

internal class ReadingColorAdapter(private val kind: ReadingColor) : BaseListAdapter<Int?, ReadingColorAdapter.Holder>() {
  var onChoose: ((ReadingColor, Int?) -> Unit)? = null

  class Holder(parent: ViewGroup) : RecyclerView.ViewHolder(FrameLayout(parent.context)) {
    val swatch = ImageView(parent.context)

    init {
      val inset = 4.dpi
      val side = 32.dpi
      swatch.let {
        it.id = R.id.swatch_circle
        it.isDuplicateParentStateEnabled = true
        it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        it.setPadding(inset, inset, inset, inset)
      }
      (itemView as FrameLayout).let {
        it.layoutParams = RecyclerView.LayoutParams(48.dpi, ViewGroup.LayoutParams.MATCH_PARENT)
        it.isClickable = true
        it.isFocusable = true
        it.addView(swatch, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
      }
    }
  }

  private val presets = kind.swatches.map { it or Color.BLACK }
  private var selected: Int? = null
  private var paper = Color.WHITE
  private var accent = Color.BLACK

  init {
    updateItems(listOf<Int?>(null) + presets)
  }

  override fun key(data: Int?) = data?.toString() ?: CUSTOM_COLOR_KEY

  fun render(value: Int?, background: Int, border: Int) {
    if (selected == value && paper == background && accent == border) {
      return
    }
    selected = value
    paper = background
    accent = border
    notifyItemRangeChanged(0, itemCount)
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent)

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val context = holder.itemView.context
    val preset = item(position)
    val value = preset ?: selected?.takeUnless { it in presets }
    val checked = null != value && selected == value
    val fill = value ?: paper
    val ink = Palette.contrast(fill)
    val label = if (null == preset) {
      context.getString(kind.prompt)
    } else {
      val code = context.getString(R.string.reader_color_code, preset and 0xffffff)
      context.getString(R.string.reader_theme_color, context.getString(kind.label), code)
    }
    val background = GradientDrawable().apply {
      if (ReadingColor.INK == kind) {
        this.shape = GradientDrawable.OVAL
      } else {
        this.cornerRadius = 12.dpf
      }
      this.setColor(fill)
      val stroke = if (checked) { 2.dpi } else { 1.dpi }
      val border = if (checked) { accent } else { ColorUtils.setAlphaComponent(ink, if (null == preset) { 88 } else { 32 }) }
      this.setStroke(stroke.coerceAtLeast(1), border)
    }
    holder.let { views ->
      views.swatch.let {
        it.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 40)), background, null)
        it.setImageResource(if (null == preset) { R.drawable.ic_add } else { 0 })
        it.setColorFilter(ink)
      }
      views.itemView.let {
        it.isSelected = checked
        it.contentDescription = label
        TooltipCompat.setTooltipText(it, label)
        it.setClickAction(key(preset)) { onChoose?.invoke(kind, preset) }
      }
    }
  }
}
