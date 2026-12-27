package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.turnMode
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.theme.Palette

internal data class SheetColors(val paper: Int, val ink: Int, val accent: Int) {
  val muted = ColorUtils.blendARGB(paper, ink, .32f)
  val surface = ColorUtils.blendARGB(paper, ink, .09f)

  fun paint(button: MaterialButton, selected: Boolean = false, fill: Int = surface) {
    val color = if (selected) { accent } else { fill }
    val label = if (selected) { Palette.contrast(color) } else { ink }
    button.run {
      isSelected = selected
      strokeWidth = 0
      backgroundTintList = ColorStateList.valueOf(color)
      setTextColor(label)
      iconTint = ColorStateList.valueOf(label)
      rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(label, 40))
      alpha = if (isEnabled) { 1f } else { .48f }
    }
  }

  fun swatch(button: MaterialButton, selected: Boolean, fill: Int) {
    paint(button, false, fill)
    button.run {
      isSelected = selected
      strokeWidth = if (selected) { 3.dpi } else { 1.dpi }
      strokeColor = ColorStateList.valueOf(if (selected) { Palette.contrast(fill) } else { ColorUtils.setAlphaComponent(ink, 42) })
    }
  }
}

internal data class SettingsPage(val index: Int, val options: Options, val colors: SheetColors, val speaking: Boolean)

internal class ReadingSettingsAdapter(private val settings: ReadingContract.ISettings) : BaseListAdapter<SettingsPage, ReadingSettingsAdapter.Holder>() {
  var onOpenPanel: ((ReadingPanel) -> Unit)? = null
  var onOpenFont: (() -> Unit)? = null
  var onChooseScript: (() -> Unit)? = null
  var onOpenSettings: (() -> Unit)? = null
  var onStartAuto: (() -> Unit)? = null
  var onSpeech: (() -> Unit)? = null

  class Holder(view: ViewGroup) : RecyclerView.ViewHolder(view)

  private var mode = Mode.COVER

  override fun key(data: SettingsPage) = data.index.toString()
  override fun getItemViewType(position: Int) = item(position).index

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val page = if (0 == viewType) {
      TypographyPage(parent.context).also { typography ->
        typography.connect(settings)
        typography.onOpenPanel = { onOpenPanel?.invoke(it) }
        typography.onOpenFont = { onOpenFont?.invoke() }
        typography.onChooseScript = { onChooseScript?.invoke() }
      }
    } else {
      PlaybackPage(parent.context).also { playback ->
        playback.connect(settings)
        playback.onStartAuto = { onStartAuto?.invoke() }
        playback.onSpeech = { onSpeech?.invoke() }
        playback.onOpenSettings = { onOpenSettings?.invoke() }
      }
    }
    page.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return Holder(page)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val data = item(position)
    when (val view = holder.itemView) {
      is TypographyPage -> view.render(data)
      is PlaybackPage   -> view.render(data, mode)
    }
  }

  override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
    val view = holder.itemView
    if (view is PlaybackPage && payloads.isNotEmpty() && payloads.all { it is Mode }) {
      // Several taps can arrive before the next layout. Only the latest target matters.
      view.selectMode(mode)
    } else {
      onBindViewHolder(holder, position)
    }
  }

  /** Returns true when only the turn mode changed and the other panels can stay as they are. */
  fun render(options: Options, colors: SheetColors, speaking: Boolean): Boolean {
    // Keep the mode out of both page snapshots so its payload never replaces a page.
    val next = options.turnMode
    val changed = mode != next
    mode = next
    val playback = SettingsPage(1, Options(options.values - PreferenceKeys.TURN_MODE), colors, speaking)
    if (1 < itemCount && item(1) == playback) {
      if (changed) {
        notifyItemChanged(1, next)
      }
      return changed
    }
    updateItems(listOf(playback.copy(index = 0), playback))
    return false
  }
}
