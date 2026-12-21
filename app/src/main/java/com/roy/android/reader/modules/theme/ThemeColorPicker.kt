package com.roy.android.reader.modules.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.text.InputType
import android.util.AttributeSet
import android.util.SparseArray
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.centerInputText
import com.roy.android.reader.modules.settings.ColorCode
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.theme.Typography
import kotlin.math.roundToInt
import com.google.android.material.R as MaterialR

internal class ThemeColorPicker(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  var onColorChanged: (Int) -> Unit = {}
  var onValidityChanged: (Boolean) -> Unit = {}
  var valid = true
    private set

  private val hsv = FloatArray(3)
  private var color = Color.TRANSPARENT
  private var writingHex = false
  private val hue = Channel(context)
  private val saturation = Channel(context)
  private val brightness = Channel(context)
  private val sample = GradientDrawable().apply { this.shape = GradientDrawable.OVAL }
  private val box = TextInputLayout(context, null, MaterialR.attr.textInputOutlinedDenseStyle).apply {
    this.hint = context.getString(R.string.theme_hex)
    this.isErrorEnabled = true
  }
  private val hex = TextInputEditText(box.context).apply {
    this.isSaveEnabled = false
    this.textSize = 16f
    this.textDirection = TEXT_DIRECTION_LTR
    this.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
    this.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    this.minHeight = 48.dpi
    this.setSingleLine()
    this.setSelectAllOnFocus(true)
    this.centerInputText()
  }

  init {
    orientation = VERTICAL
    hue.configure(R.string.theme_hue, 360, R.string.theme_degrees) { adjust(0, it.toFloat()) }
    hue.gradient(intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED))
    saturation.configure(R.string.theme_saturation, 100, R.string.unit_percent) { adjust(1, it / 100f) }
    brightness.configure(R.string.theme_value, 100, R.string.unit_percent) { adjust(2, it / 100f) }
    addView(hue, MATCH_PARENT, WRAP_CONTENT)
    addView(saturation, MATCH_PARENT, WRAP_CONTENT)
    addView(brightness, MATCH_PARENT, WRAP_CONTENT)
    box.addView(hex, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    val row = LinearLayout(context).apply {
      this.orientation = HORIZONTAL
      this.isBaselineAligned = false
      val circle = View(context).apply {
        this.background = sample
        this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      }
      this.addView(circle, LayoutParams(48.dpi, 48.dpi).apply {
        this.topMargin = 8.dpi
        this.marginEnd = 16.dpi
      })
      this.addView(box, LayoutParams(0, WRAP_CONTENT, 1f))
    }
    addView(row, MATCH_PARENT, WRAP_CONTENT)
    hex.doAfterTextChanged {
      if (!writingHex) {
        editHex(it.toString().trim())
      }
    }
    bindColor(Color.WHITE)
  }

  fun paint(colors: Palette) {
    hue.paint(colors)
    saturation.paint(colors)
    brightness.paint(colors)
    sample.setStroke(1.dpi, ColorUtils.setAlphaComponent(colors.text, 56))
    hex.let {
      it.setTextColor(colors.text)
      it.highlightColor = ColorUtils.setAlphaComponent(colors.actionControl, 64)
    }
    box.let {
      it.isHintAnimationEnabled = !colors.eink
      it.boxStrokeColor = colors.actionControl
      it.defaultHintTextColor = ColorStateList.valueOf(colors.muted)
      it.hintTextColor = ColorStateList.valueOf(colors.actionText)
      if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
        it.setCursorColor(ColorStateList.valueOf(colors.actionControl))
      }
    }
  }

  fun bindColor(color: Int, force: Boolean = false) {
    val rgb = color or Color.BLACK
    if (!force && rgb == this.color) {
      return
    }
    Color.colorToHSV(rgb, hsv)
    render(rgb)
    writeHex()
    updateValidity(true)
  }

  // The retained hierarchy survives host recreation. Explicit page state also survives process death.
  fun saveEdit() = Bundle().apply {
    this.putInt(STATE_COLOR, color)
    this.putFloatArray(STATE_HSV, hsv.copyOf())
    this.putString(STATE_TEXT, hex.text.toString())
    this.putInt(STATE_START, hex.selectionStart)
    this.putInt(STATE_END, hex.selectionEnd)
  }

  fun restoreEdit(state: Bundle) {
    val channels = state.getFloatArray(STATE_HSV)?.takeIf { it.size == hsv.size } ?: return
    val raw = state.getString(STATE_TEXT) ?: return
    channels.copyInto(hsv)
    render(state.getInt(STATE_COLOR))
    writeHex(raw, state.getInt(STATE_START, raw.length), state.getInt(STATE_END, raw.length))
    updateValidity(ColorCode.optionalPrefix.matches(raw.trim()), notify = false)
  }

  // The input and all three sliders must restore as a single edit, including the cursor and error.
  override fun dispatchSaveInstanceState(container: SparseArray<Parcelable>) = dispatchFreezeSelfOnly(container)
  override fun dispatchRestoreInstanceState(container: SparseArray<Parcelable>) = dispatchThawSelfOnly(container)

  override fun onSaveInstanceState(): Parcelable {
    val parentState = super.onSaveInstanceState()
    return saveEdit().apply { this.putParcelable(STATE_PARENT, parentState) }
  }

  override fun onRestoreInstanceState(state: Parcelable?) {
    if (state !is Bundle) {
      super.onRestoreInstanceState(state)
      return
    }
    super.onRestoreInstanceState(BundleCompat.getParcelable(state, STATE_PARENT, Parcelable::class.java))
    restoreEdit(state)
  }

  private fun writeHex(
    text: String = context.getString(R.string.reader_color_code, color and 0xffffff),
    start: Int = text.length,
    end: Int = text.length
  ) {
    writingHex = true
    try {
      hex.let {
        it.setText(text)
        it.setSelection(start.coerceIn(0, it.length()), end.coerceIn(0, it.length()))
      }
    } finally {
      writingHex = false
    }
  }

  private fun editHex(text: String) {
    if (!ColorCode.optionalPrefix.matches(text)) {
      updateValidity(false)
      return
    }
    val rgb = text.removePrefix(ColorCode.PREFIX).toInt(16) or Color.BLACK
    val previousHue = hsv[0]
    val previousSaturation = hsv[1]
    Color.colorToHSV(rgb, hsv)
    // An achromatic RGB value cannot represent the hue needed to resume editing.
    if (0f == hsv[1]) {
      hsv[0] = previousHue
    }
    if (0f == hsv[2]) {
      hsv[1] = previousSaturation
    }
    publish(rgb, updateHex = false)
  }

  private fun updateValidity(value: Boolean, notify: Boolean = true) {
    if (valid != value) {
      valid = value
      box.error = if (value) { null } else { context.getString(R.string.invalid_color) }
      if (notify) {
        onValidityChanged(value)
      }
    }
  }

  private fun adjust(index: Int, value: Float) {
    // Preserve the other channels' exact values when the user edits a rounded slider.
    hsv[index] = value
    publish(Color.HSVToColor(hsv), updateHex = true)
  }

  private fun publish(rgb: Int, updateHex: Boolean) {
    val changed = color != rgb
    render(rgb)
    if (updateHex && (changed || !valid)) {
      writeHex()
    }
    updateValidity(true)
    if (changed) {
      onColorChanged(rgb)
    }
  }

  private fun render(rgb: Int) {
    color = rgb
    val fullHue = Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
    val fullValue = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f))
    hue.display(hsv[0].roundToInt(), fullHue)
    saturation.display((hsv[1] * 100f).roundToInt(), fullValue, Color.WHITE, fullHue)
    brightness.display((hsv[2] * 100f).roundToInt(), rgb, Color.BLACK, fullValue)
    sample.setColor(rgb)
  }

  // Keep the platform's keyboard, accessibility and drag handling for each gradient.
  private class Channel(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val label = caption()
    private val number = caption()
    private val track = GradientDrawable().apply {
      this.orientation = GradientDrawable.Orientation.LEFT_RIGHT
      this.cornerRadius = 6.dpf
      this.setSize(-1, 12.dpi)
    }
    private val slider = SeekBar(context).apply {
      val rim = GradientDrawable().apply {
        this.shape = GradientDrawable.OVAL
        this.setSize(24.dpi, 24.dpi)
        this.setColor(0x66000000)
      }
      val center = GradientDrawable().apply {
        this.shape = GradientDrawable.OVAL
        this.setStroke(2.dpi, Color.WHITE)
      }
      this.thumbTintList = null
      this.progressTintList = null
      this.splitTrack = false
      this.progressDrawable = track
      this.thumb = LayerDrawable(arrayOf(rim, center)).apply {
        this.setLayerInset(1, 1.dpi, 1.dpi, 1.dpi, 1.dpi)
      }
      this.isSaveEnabled = false
      this.setPadding(12.dpi, 18.dpi, 12.dpi, 18.dpi)
    }
    // SeekBar applies its tint by mutating the thumb, which can clone its child drawables.
    private val knob = (slider.thumb as LayerDrawable).getDrawable(1) as GradientDrawable
    private var lastEndColor = Color.TRANSPARENT
    private var lastValue = -1
    @StringRes private var unit = R.string.unit_percent

    init {
      orientation = VERTICAL
      val labels = LinearLayout(context).apply {
        this.orientation = HORIZONTAL
        this.gravity = Gravity.CENTER_VERTICAL
        this.addView(label, LayoutParams(0, WRAP_CONTENT, 1f))
        this.addView(number, WRAP_CONTENT, WRAP_CONTENT)
      }
      addView(labels, MATCH_PARENT, WRAP_CONTENT)
      addView(slider, MATCH_PARENT, 48.dpi)
    }

    private fun caption() = TextView(context).apply {
      this.typeface = Typography.regular(context)
      this.textSize = 14f
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun configure(@StringRes title: Int, limit: Int, @StringRes format: Int, onEdit: (Int) -> Unit) {
      unit = format
      label.setText(title)
      slider.let {
        it.contentDescription = label.text
        it.max = limit
        it.keyProgressIncrement = 1
        it.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
          override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
            if (fromUser) {
              onEdit(progress)
            }
          }

          override fun onStartTrackingTouch(seekBar: SeekBar) {}
          override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
      }
    }

    fun gradient(colors: IntArray) = track.setColors(colors)

    fun display(value: Int, tint: Int, start: Int = Color.TRANSPARENT, end: Int = Color.TRANSPARENT) {
      if (end != lastEndColor) {
        lastEndColor = end
        gradient(intArrayOf(start, end))
      }
      knob.setColor(tint)
      if (value != lastValue) {
        lastValue = value
        val text = context.getString(unit, value)
        number.text = text
        slider.progress = value
        ViewCompat.setStateDescription(slider, text)
      }
    }

    fun paint(colors: Palette) {
      label.setTextColor(colors.text)
      number.setTextColor(colors.actionText)
      track.setStroke(1.dpi, ColorUtils.setAlphaComponent(colors.text, 48))
      (slider.background as? RippleDrawable)?.setColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(colors.actionControl, 56)))
    }
  }

  private companion object {
    const val STATE_PARENT = "parent"
    const val STATE_COLOR = "color"
    const val STATE_HSV = "hsv"
    const val STATE_TEXT = "text"
    const val STATE_START = "start"
    const val STATE_END = "end"
  }
}
