package com.roy.android.reader.modules.library

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Line
import android.widget.ProgressBar
import android.widget.ScrollView
import androidx.core.graphics.ColorUtils
import com.google.android.material.R as Material
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.data.Task
import com.roy.android.reader.theme.Palette

internal class LoadingView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : ScrollView(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val surface = GradientDrawable().apply { this.cornerRadius = 28.dpf }
  private val card = LinearLayout(context).apply {
    this.orientation = LinearLayout.VERTICAL
    this.background = surface
    this.setPaddingRelative(24.dpi, 24.dpi, 24.dpi, 16.dpi)
  }
  private val title = context.rowText(NO_ID, 24).apply {
    this.setTextAppearance(Material.style.TextAppearance_Material3_HeadlineSmall)
    this.setText(R.string.import_loading)
  }
  private val status = context.rowText(NO_ID, 14, lines = 2).apply {
    this.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
  }
  private val meter = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
  private val percent = context.rowText(NO_ID, 14, lines = 1)
  val cancel = MaterialButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
    this.isAllCaps = false
    this.setTextAppearance(Material.style.TextAppearance_Material3_LabelLarge)
    this.minHeight = 48.dpi
    this.minWidth = 64.dpi
    this.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
    this.setText(R.string.cancel)
  }
  private var eink = false
  private var value = -1

  init {
    id = R.id.import_loading
    isFillViewport = true
    isSaveFromParentEnabled = false
    val actions = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      this.addView(percent, Line(0, WRAP_CONTENT, 1f))
      this.addView(cancel, WRAP_CONTENT, WRAP_CONTENT)
    }
    card.run {
      addView(title, MATCH_PARENT, WRAP_CONTENT)
      addView(status, Line(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
      addView(meter, Line(MATCH_PARENT, 4.dpi).apply { this.topMargin = 16.dpi })
      addView(actions, Line(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
    }
    // Allow the cancel action to scroll into reach in short landscape and split-screen windows.
    val body = FrameLayout(context).apply {
      this.setPadding(0, 16.dpi, 0, 16.dpi)
      this.addView(card, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
    }
    addView(body, MATCH_PARENT, WRAP_CONTENT)
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val available = MeasureSpec.getSize(widthMeasureSpec)
    card.layoutParams.width = (available - 48.dpi).coerceIn(1, 360.dpi)
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  fun paint(colors: Palette) {
    eink = colors.eink
    setBackgroundColor(if (eink) { colors.background } else { 0x52000000 })
    card.elevation = if (eink) { 0f } else { 6.dpf }
    surface.let {
      it.setColor(colors.containerHigh)
      it.setStroke(if (eink) { 1.dpi } else { 0 }, colors.text)
    }
    title.setTextColor(colors.text)
    status.setTextColor(colors.muted)
    percent.setTextColor(colors.text)
    val ink = colors.actionText
    cancel.let {
      it.setTextColor(ink)
      it.rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 36))
    }
    val tint = ColorStateList.valueOf(ink)
    meter.let {
      it.progressTintList = tint
      it.indeterminateTintList = tint
      it.progressBackgroundTintList = ColorStateList.valueOf(colors.outlineVariant)
    }
    updateProgress()
  }

  fun render(task: Task) {
    if (task.message != status.text) {
      status.text = task.message
    }
    val next = task.percent.coerceIn(-1, 100)
    if (value != next) {
      value = next
      updateProgress()
    }
  }

  private fun updateProgress() {
    val known = 0 <= value
    meter.let {
      it.isIndeterminate = !known && !eink
      it.progress = value.coerceAtLeast(0)
    }
    percent.text = if (known) { resources.getString(R.string.unit_percent, value) } else { null }
  }
}
