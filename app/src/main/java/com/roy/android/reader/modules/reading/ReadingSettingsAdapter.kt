package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.database.Options
import com.roy.android.reader.theme.Palette

internal data class SheetColors(val paper: Int, val ink: Int, val accent: Int) {
  val muted = ColorUtils.blendARGB(paper, ink, .32f)
  val surface = ColorUtils.blendARGB(paper, ink, .09f)

  fun paint(button: MaterialButton, selected: Boolean = false, fill: Int = surface) {
    val color = if (selected) ink else fill
    val label = if (selected) Palette.contrast(color) else ink
    button.run {
      isSelected = selected
      backgroundTintList = ColorStateList.valueOf(color)
      setTextColor(label)
      iconTint = ColorStateList.valueOf(label)
      rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(label, 40))
      alpha = if (isEnabled) 1f else .48f
    }
  }

  fun swatch(button: MaterialButton, selected: Boolean, fill: Int) {
    paint(button, false, fill)
    button.run {
      isSelected = selected
      val density = resources.displayMetrics.density
      strokeWidth = ((if (selected) 3 else 1) * density).toInt()
      strokeColor = ColorStateList.valueOf(if (selected) Palette.contrast(fill) else ColorUtils.setAlphaComponent(ink, 42))
    }
  }
}

internal data class SettingsPage(val index: Int, val options: Options, val colors: SheetColors, val speaking: Boolean)

internal class ReadingSettingsAdapter(
  private val host: AppCompatActivity,
  private val openPanel: (ReadingPanel) -> Unit,
  private val startAuto: () -> Unit,
  private val speech: () -> Unit
) : BaseListAdapter<SettingsPage, ReadingSettingsAdapter.Holder>() {
  class Holder(view: ViewGroup) : RecyclerView.ViewHolder(view)

  override fun key(data: SettingsPage) = data.index.toString()
  override fun getItemViewType(position: Int) = item(position).index

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val page = if (0 == viewType) {
      TypographyPage(parent.context).also { it.connect(host, openPanel) }
    } else {
      PlaybackPage(parent.context).also { it.connect(startAuto, speech) }
    }
    page.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return Holder(page)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val data = item(position)
    when (val view = holder.itemView) {
      is TypographyPage -> view.render(data)
      is PlaybackPage   -> view.render(data)
    }
  }

  fun render(options: Options, colors: SheetColors, speaking: Boolean) {
    updateItems(listOf(SettingsPage(0, options, colors, speaking), SettingsPage(1, options, colors, speaking)))
  }
}
