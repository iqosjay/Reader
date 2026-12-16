package com.roy.android.reader.modules.theme

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ItemThemeFamilyBinding
import com.roy.android.reader.databinding.ItemThemeSwatchBinding
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt

class ThemePaletteAdapter(private val select: (Int) -> Unit) : BaseListAdapter<ThemePaletteEntry, ThemePaletteAdapter.Holder>() {
  class Holder(val views: ViewBinding) : RecyclerView.ViewHolder(views.root)

  private var selected = RecyclerView.NO_POSITION
  private var foreground = 0

  override fun key(data: ThemePaletteEntry) = data.color?.toString() ?: data.label

  fun isHeading(position: Int) = null == item(position).color

  override fun getItemViewType(position: Int) = if (isHeading(position)) R.layout.item_theme_family else R.layout.item_theme_swatch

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
    val inflater = LayoutInflater.from(parent.context)
    return if (R.layout.item_theme_family == viewType) {
      Holder(ItemThemeFamilyBinding.inflate(inflater, parent, false))
    } else {
      Holder(ItemThemeSwatchBinding.inflate(inflater, parent, false))
    }
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val entry = item(position)
    when (val views = holder.views) {
      is ItemThemeFamilyBinding -> views.root.let {
        ViewCompat.setAccessibilityHeading(it, true)
        it.text = entry.label
        it.setTextColor(foreground)
      }
      is ItemThemeSwatchBinding -> {
        val color = entry.color ?: return
        val ink = Palette.onSwatch(color)
        val checked = selected == position
        val width = views.root.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        val fill = GradientDrawable().apply {
          this.shape = GradientDrawable.OVAL
          setColor(color)
          setStroke(width, ColorUtils.setAlphaComponent(ink, 76))
        }
        views.swatchCircle.let {
          it.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 40)), fill, null)
          it.setImageResource(if (checked) R.drawable.ic_palette_check else 0)
          it.setColorFilter(ink)
        }
        views.root.let {
          it.isSelected = checked
          it.contentDescription = entry.label
          TooltipCompat.setTooltipText(it, entry.label)
          it.setClickAction(key(entry)) { select(color) }
        }
      }
    }
  }
}
