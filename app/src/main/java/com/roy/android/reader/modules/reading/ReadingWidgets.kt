package com.roy.android.reader.modules.reading

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.theme.R as ThemeR
import com.roy.android.reader.theme.Typography

internal fun View.readingRipple(borderless: Boolean = false) {
  val attr = if (borderless) {
    androidx.appcompat.R.attr.selectableItemBackgroundBorderless
  } else {
    androidx.appcompat.R.attr.selectableItemBackground
  }
  val value = TypedValue()
  if (context.theme.resolveAttribute(attr, value, true)) {
    setBackgroundResource(value.resourceId)
  }
  isFocusable = true
  isClickable = true
}

internal fun Context.readingText(@IdRes id: Int, @StringRes label: Int, sp: Int) = TextView(this).also {
  it.id = id
  it.typeface = Typography.regular(this)
  it.textSize = sp.toFloat()
  if (0 != label) {
    it.setText(label)
  }
}

internal fun Context.readingGlyph(@IdRes id: Int, @StringRes glyph: Int) = readingText(id, glyph, 24).also {
  it.typeface = ResourcesCompat.getFont(this, ThemeR.font.material_icons)
  it.gravity = Gravity.CENTER
}

internal fun Context.readingRow(vararg cells: View) = LinearLayout(this).also { row ->
  row.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
  row.gravity = Gravity.CENTER_VERTICAL
  row.minimumHeight = 48.dpi
  cells.forEach { row.addView(it) }
}

internal fun Context.readingColumn(vararg rows: View) = LinearLayout(this).also { column ->
  column.orientation = LinearLayout.VERTICAL
  column.gravity = Gravity.CENTER_VERTICAL
  rows.forEach { column.addView(it) }
}

internal fun Context.readingAction(@IdRes id: Int, @StringRes text: Int) =
  MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).also {
    it.id = id
    it.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, 48.dpi)
    it.isAllCaps = false
    it.letterSpacing = 0f
    it.maxLines = 2
    it.ellipsize = TextUtils.TruncateAt.END
    it.typeface = Typography.regular(this)
    it.textSize = 14f
    it.gravity = Gravity.CENTER
    it.minWidth = 48.dpi
    it.insetTop = 4.dpi
    it.insetBottom = 4.dpi
    it.cornerRadius = 20.dpi
    it.setPaddingRelative(4.dpi, it.paddingTop, 4.dpi, it.paddingBottom)
    if (0 != text) {
      it.setText(text)
    }
  }

internal fun Context.readingOption(@IdRes id: Int, @StringRes text: Int = 0, sp: Int = 12, weight: Float = 1f) =
  readingAction(id, text).also { button ->
    button.layoutParams = LinearLayout.LayoutParams(0, 48.dpi, weight).also {
      it.marginStart = 2.dpi
      it.marginEnd = 2.dpi
    }
    button.setPaddingRelative(0, button.paddingTop, 0, button.paddingBottom)
    button.textSize = sp.toFloat()
    button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
    button.iconPadding = 0
    button.iconSize = 22.dpi
  }

// Repaginate once on release. Keyboard and accessibility changes have no touch release.
internal fun Slider.commitOnRelease(commit: (Int) -> Unit) {
  var dragging = false
  addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
    override fun onStartTrackingTouch(slider: Slider) {
      dragging = true
    }

    override fun onStopTrackingTouch(slider: Slider) {
      dragging = false
      commit(slider.value.toInt())
    }
  })
  addOnChangeListener { _, value, fromUser ->
    if (fromUser && !dragging) {
      commit(value.toInt())
    }
  }
}
