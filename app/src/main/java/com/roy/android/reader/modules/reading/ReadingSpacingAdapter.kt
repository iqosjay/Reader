package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.theme.Typography

internal data class ReadingSpacingRow(val key: String, val value: Int, val ink: Int, val accent: Int, val track: Int)

internal class ReadingSpacingAdapter(
  private val change: (String, Int) -> Unit
) : BaseListAdapter<ReadingSpacingRow, ReadingSpacingAdapter.Holder>() {
  class Holder(parent: ViewGroup) : RecyclerView.ViewHolder(LinearLayout(parent.context)) {
    val label = TextView(parent.context)
    val slider = SeekBar(parent.context)
    val value = TextView(parent.context)

    init {
      val edge = 8.dpi
      (itemView as LinearLayout).let {
        it.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        it.orientation = LinearLayout.HORIZONTAL
        it.gravity = Gravity.CENTER_VERTICAL
        it.setPaddingRelative(edge, 0, edge, 0)
        it.addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 3f))
        it.addView(slider, LinearLayout.LayoutParams(0, 48.dpi, 5f))
        it.addView(value, LinearLayout.LayoutParams(0, WRAP_CONTENT, 2f))
      }
      for (text in listOf(label, value)) {
        text.let {
          it.typeface = Typography.regular(parent.context)
          it.textSize = 14f
          it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
      }
      value.gravity = Gravity.END
      slider.isSaveEnabled = false
    }
  }

  override fun key(data: ReadingSpacingRow) = data.key

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent)

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val row = item(position)
    val spec = settings.getValue(row.key)
    val context = holder.itemView.context
    val tint = ColorStateList.valueOf(row.accent)
    fun display(number: Int) {
      val text = spec.display(context, number)
      holder.value.text = text
      ViewCompat.setStateDescription(holder.slider, text)
    }
    holder.let { views ->
      views.label.let {
        it.setText(spec.label)
        it.setTextColor(row.ink)
      }
      views.value.setTextColor(row.accent)
      views.slider.let {
        it.setOnSeekBarChangeListener(null)
        it.contentDescription = views.label.text
        it.thumbTintList = tint
        it.progressTintList = tint
        it.progressBackgroundTintList = ColorStateList.valueOf(row.track)
        it.max = spec.values.lastIndex
        it.progress = spec.values.indexOf(row.value)
        display(row.value)
        it.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
          private var dragging = false

          override fun onStartTrackingTouch(seekBar: SeekBar) {
            dragging = true
          }

          override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
            if (fromUser) {
              val number = spec.values[progress]
              display(number)
              // Keyboard and accessibility actions have no touch release event.
              if (!dragging) {
                change(row.key, number)
              }
            }
          }

          override fun onStopTrackingTouch(seekBar: SeekBar) {
            // Reflow the book only once per drag.
            dragging = false
            change(row.key, spec.values[seekBar.progress])
          }
        })
      }
    }
  }

  override fun onViewRecycled(holder: Holder) {
    holder.slider.setOnSeekBarChangeListener(null)
    super.onViewRecycled(holder)
  }
}
