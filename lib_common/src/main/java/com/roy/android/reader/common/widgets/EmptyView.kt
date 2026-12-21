package com.roy.android.reader.common.widgets

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.text.Layout
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.roy.android.reader.common.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi

class EmptyView(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : FrameLayout(context, attrs, defStyleAttr, defStyleRes) {
  constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val image = ImageView(context).apply {
    this.id = R.id.common_empty_image
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    this.scaleType = ImageView.ScaleType.FIT_CENTER
    this.setImageResource(R.drawable.ic_common_empty_list)
  }
  private val message = label(R.id.common_empty_text, 16f, 320, com.google.android.material.R.attr.textAppearanceSubtitle1, android.R.attr.textColorPrimary)
  private val explanation = label(R.id.common_empty_hint, 14f, 280, com.google.android.material.R.attr.textAppearanceBody2, android.R.attr.textColorSecondary)

  private fun label(id: Int, size: Float, width: Int, appearance: Int, color: Int): TextView {
    // Framework attributes precede application attributes in the sorted style lookup.
    val styles = context.obtainStyledAttributes(intArrayOf(color, appearance))
    try {
      return TextView(context).apply {
        this.id = id
        this.gravity = Gravity.CENTER
        this.breakStrategy = Layout.BREAK_STRATEGY_BALANCED
        this.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        this.maxWidth = width.dpi
        val style = styles.getResourceId(1, 0)
        if (0 != style) {
          this.setTextAppearance(style)
        }
        styles.getColorStateList(0)?.let { this.setTextColor(it) }
        this.textSize = size
      }
    } finally {
      styles.recycle()
    }
  }

  private var icon = R.drawable.ic_common_empty_list
  private var tint: Int? = null

  init {
    val column = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER
      this.orientation = LinearLayout.VERTICAL
      this.setPadding(24.dpi, 0, 24.dpi, 0)
      this.addView(image, 96.dpi, 88.dpi)
      this.addView(message, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
      this.addView(explanation, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
    }
    addView(column, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
    val attributes = context.obtainStyledAttributes(attrs, R.styleable.EmptyView, defStyleAttr, defStyleRes)
    try {
      setImageResource(attributes.getResourceId(R.styleable.EmptyView_empty_icon, icon))
      setText(attributes.getText(R.styleable.EmptyView_empty_text) ?: context.getText(R.string.common_empty_view_default))
      setHint(attributes.getText(R.styleable.EmptyView_empty_hint))
      if (attributes.hasValue(R.styleable.EmptyView_empty_icon_tint)) {
        setIconTint(attributes.getColor(R.styleable.EmptyView_empty_icon_tint, 0))
      }
      if (attributes.hasValue(R.styleable.EmptyView_empty_text_color)) {
        setTextColor(attributes.getColor(R.styleable.EmptyView_empty_text_color, 0))
      }
    } finally {
      attributes.recycle()
    }
  }

  fun setImageResource(@DrawableRes resId: Int) {
    if (icon != resId) {
      icon = resId
      image.setImageResource(resId)
      tint?.let { setIconTint(it) }
      requestLayout()
    }
  }

  fun setIconTint(@ColorInt color: Int) {
    tint = color
    image.let { illustration ->
      if (R.drawable.ic_common_empty_list == icon) {
        // The original illustration is a shaded bitmap. A flat tint would hide its checkmarks.
        illustration.colorFilter = ColorMatrixColorFilter(floatArrayOf(
          0f, 0f, 0f, 0f, Color.red(color).toFloat(),
          0f, 0f, 0f, 0f, Color.green(color).toFloat(),
          0f, 0f, 0f, 0f, Color.blue(color).toFloat(),
          -.3f, -.6f, -.1f, 1f, 0f
        ))
      } else {
        illustration.setColorFilter(color)
      }
    }
  }

  fun setText(text: CharSequence?) {
    message.text = text
  }

  fun setText(@StringRes resId: Int) {
    message.setText(resId)
  }

  fun setHint(hint: CharSequence?) {
    explanation.let {
      it.text = hint
      it.isVisible = !hint.isNullOrBlank()
    }
  }

  fun setTextColor(@ColorInt color: Int) {
    message.setTextColor(color)
  }

  fun setHintTextColor(@ColorInt color: Int) {
    explanation.setTextColor(color)
  }

  override fun onMeasure(widthSpec: Int, heightSpec: Int) {
    // In short pickers and split screen, keep the explanation ahead of the decoration.
    val height = MeasureSpec.getSize(heightSpec)
    val minimum = 120.dpf + message.lineHeight + if (explanation.isVisible) { 3 * explanation.lineHeight } else { 0 }
    val compact = MeasureSpec.UNSPECIFIED != MeasureSpec.getMode(heightSpec) && height < minimum
    val showImage = 0 != icon && !compact
    image.isVisible = showImage
    (message.layoutParams as LinearLayout.LayoutParams).topMargin = if (showImage) { 16.dpi } else { 0 }
    super.onMeasure(widthSpec, heightSpec)
  }
}
