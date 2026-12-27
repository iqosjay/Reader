package com.roy.android.reader.modules.reading

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.slider.Slider
import com.google.android.material.slider.TickVisibilityMode
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.theme.Typography

internal data class ReadingSpacingRow(val key: String, val value: Int, val ink: Int, val accent: Int, val track: Int)

internal class ReadingSpacingAdapter : BaseListAdapter<ReadingSpacingRow, ReadingSpacingAdapter.Holder>() {
  var onChange: ((String, Int) -> Unit)? = null

  class Holder(parent: ViewGroup) : RecyclerView.ViewHolder(LinearLayout(parent.context)) {
    val label = TextView(parent.context)
    val slider = Slider(parent.context)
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
        it.clearOnChangeListeners()
        it.clearOnSliderTouchListeners()
        it.contentDescription = views.label.text
        it.thumbTintList = tint
        it.trackActiveTintList = tint
        it.trackInactiveTintList = ColorStateList.valueOf(row.track)
        it.valueTo = spec.values.lastIndex.toFloat()
        it.stepSize = 1f
        it.tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
        it.value = spec.values.indexOf(row.value).coerceAtLeast(0).toFloat()
        it.setLabelFormatter { value -> spec.display(context, spec.values[value.toInt()]) }
        display(row.value)
        it.addOnChangeListener { _, value, fromUser ->
          if (fromUser) {
            display(spec.values[value.toInt()])
          }
        }
        it.commitOnRelease { index -> onChange?.invoke(row.key, spec.values[index]) }
      }
    }
  }

  override fun onViewRecycled(holder: Holder) {
    holder.slider.let {
      it.clearOnChangeListeners()
      it.clearOnSliderTouchListeners()
    }
    super.onViewRecycled(holder)
  }
}
