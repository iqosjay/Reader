package com.roy.android.reader.common.widgets

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.roy.android.reader.common.R
import com.roy.android.reader.common.databinding.WidgetCommonEmptyBinding
import kotlin.math.roundToInt

class EmptyView(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : FrameLayout(context, attrs, defStyleAttr, defStyleRes) {
  constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = WidgetCommonEmptyBinding.inflate(LayoutInflater.from(context), this, true)
  private val dp = resources.displayMetrics.density
  private var icon = R.drawable.ic_common_empty_list
  private var tint: Int? = null

  init {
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
      views.commonEmptyImage.setImageResource(resId)
      tint?.let { setIconTint(it) }
      requestLayout()
    }
  }

  fun setIconTint(@ColorInt color: Int) {
    tint = color
    views.commonEmptyImage.let { image ->
      if (R.drawable.ic_common_empty_list == icon) {
        // The original illustration is a shaded bitmap. A flat tint would hide its checkmarks.
        image.colorFilter = ColorMatrixColorFilter(floatArrayOf(
          0f, 0f, 0f, 0f, Color.red(color).toFloat(),
          0f, 0f, 0f, 0f, Color.green(color).toFloat(),
          0f, 0f, 0f, 0f, Color.blue(color).toFloat(),
          -.3f, -.6f, -.1f, 1f, 0f
        ))
      } else {
        image.setColorFilter(color)
      }
    }
  }

  fun setText(text: CharSequence?) {
    views.commonEmptyText.text = text
  }

  fun setText(@StringRes resId: Int) {
    views.commonEmptyText.setText(resId)
  }

  fun setHint(hint: CharSequence?) {
    views.commonEmptyHint.let {
      it.text = hint
      it.isVisible = !hint.isNullOrBlank()
    }
  }

  fun setTextColor(@ColorInt color: Int) {
    views.commonEmptyText.setTextColor(color)
  }

  fun setHintTextColor(@ColorInt color: Int) {
    views.commonEmptyHint.setTextColor(color)
  }

  override fun onMeasure(widthSpec: Int, heightSpec: Int) {
    // In short pickers and split screen, keep the explanation ahead of the decoration.
    val height = MeasureSpec.getSize(heightSpec)
    val minimum = 120 * dp + views.commonEmptyText.lineHeight + if (views.commonEmptyHint.isVisible) 3 * views.commonEmptyHint.lineHeight else 0
    val compact = MeasureSpec.UNSPECIFIED != MeasureSpec.getMode(heightSpec) && height < minimum
    val showImage = 0 != icon && !compact
    views.commonEmptyImage.isVisible = showImage
    (views.commonEmptyText.layoutParams as LinearLayout.LayoutParams).topMargin = if (showImage) (16 * dp).roundToInt() else 0
    super.onMeasure(widthSpec, heightSpec)
  }
}
