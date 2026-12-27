package com.roy.android.reader.modules.reading

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.paperPreset
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.theme.R as ThemeR
import kotlin.math.roundToInt

internal data class SpacingPreset(val leading: Int, val paragraph: Int, val letter: Int) {
  fun applyTo(options: Options) = options
    .change(PreferenceKeys.LINE_SPACING, leading)
    .change(PreferenceKeys.PARAGRAPH_SPACING, paragraph)
    .change(PreferenceKeys.LETTER_SPACING, letter)
}

internal class TypographyPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val smaller = sizeButton(R.id.smaller, R.string.reader_reduce, R.string.reader_smaller)
  private val size = context.readingText(R.id.size, 0, 14).also {
    it.layoutParams = LinearLayout.LayoutParams(40.dpi, WRAP_CONTENT)
    it.gravity = Gravity.CENTER
  }
  private val larger = sizeButton(R.id.larger, R.string.reader_enlarge, R.string.reader_larger)
  private val font = context.readingOption(R.id.font, R.string.reader_font, 14)
  private val conversion = context.readingOption(R.id.conversion, R.string.reader_conversion, 14)
  private val presets = linkedMapOf(
    spacing(R.id.tighter, R.drawable.spacing_tighter, R.string.reader_tighter) to SpacingPreset(4, 4, 0),
    spacing(R.id.normal, R.drawable.spacing_normal, R.string.reader_normal) to SpacingPreset(8, 8, 0),
    spacing(R.id.loose, R.drawable.spacing_loose, R.string.reader_loose) to SpacingPreset(12, 16, 0),
    spacing(R.id.wider, R.drawable.spacing_wider, R.string.reader_wider) to SpacingPreset(18, 16, 0),
    spacing(R.id.spread, R.drawable.spacing_spread, R.string.reader_spread) to SpacingPreset(8, 8, 12)
  )
  private val moreSpacing = context.readingOption(R.id.more_spacing, R.string.reader_spacing, weight = 2f)
  private val quickParchment = paper(R.id.quick_parchment, R.string.parchment)
  private val swatches = linkedMapOf(
    quickParchment to ReadingPaper.PARCHMENT,
    paper(R.id.white, R.string.white) to ReadingPaper.WHITE,
    paper(R.id.night, R.string.night) to ReadingPaper.NIGHT,
    paper(R.id.sage, R.string.sage) to ReadingPaper.SAGE,
    paper(R.id.oled, R.string.oled) to ReadingPaper.OLED
  )
  private val morePapers = context.readingOption(R.id.more_papers, R.string.reader_backgrounds_short, weight = 2f).also {
    it.contentDescription = context.getString(R.string.reader_backgrounds)
    it.maxLines = 1
  }
  private val sizes = settings.getValue(PreferenceKeys.FONT_SIZE).values

  init {
    addView(context.readingColumn(
      context.readingRow(smaller, size, larger, font, conversion).also { it.isBaselineAligned = false },
      context.readingRow(*presets.keys.toTypedArray(), moreSpacing),
      context.readingRow(*swatches.keys.toTypedArray(), morePapers)
    ))
  }

  private fun sizeButton(@IdRes id: Int, @StringRes label: Int, @StringRes name: Int) = context.readingOption(id, label, 18).also {
    it.includeFontPadding = false
    it.maxLines = 1
    it.typeface = ResourcesCompat.getFont(context, ThemeR.font.noto_sc)
    it.contentDescription = context.getString(name)
    it.setPadding(0, 0, 0, 0)
    it.centerSizeLabel()
  }

  private fun spacing(@IdRes id: Int, @DrawableRes icon: Int, @StringRes name: Int) = context.readingOption(id).also {
    it.setIconResource(icon)
    it.contentDescription = context.getString(name)
  }

  private fun paper(@IdRes id: Int, @StringRes name: Int) = context.readingOption(id).also {
    it.contentDescription = context.getString(name)
    TooltipCompat.setTooltipText(it, it.contentDescription)
  }

  var onOpenPanel: ((ReadingPanel) -> Unit)? = null
  var onOpenFont: (() -> Unit)? = null
  var onChooseScript: (() -> Unit)? = null

  fun connect(settings: ReadingContract.ISettings) {
    smaller.setClickAction { settings.resize(-2) }
    larger.setClickAction { settings.resize(2) }
    font.setClickAction { onOpenFont?.invoke() }
    conversion.setClickAction { onChooseScript?.invoke() }
    moreSpacing.setClickAction { onOpenPanel?.invoke(ReadingPanel.SPACING) }
    morePapers.setClickAction { onOpenPanel?.invoke(ReadingPanel.THEME) }
    presets.forEach { (button, preset) ->
      button.setClickAction { settings.chooseSpacing(preset.leading, preset.paragraph, preset.letter) }
    }
    swatches.forEach { (button, preset) ->
      button.setClickAction { settings.choosePaper(preset.ordinal) }
    }
  }

  private fun MaterialButton.centerSizeLabel() {
    // Center the visible glyphs inside the line box without moving the ripple or touch target.
    val label = text.toString()
    val bounds = Rect()
    paint.getTextBounds(label, 0, label.length, bounds)
    val metrics = paint.fontMetricsInt
    val shift = ((metrics.ascent + metrics.descent) * .5f - bounds.exactCenterY()).roundToInt()
    val inset = maxOf((paddingTop + paddingBottom) / 2, kotlin.math.abs(shift))
    setPaddingRelative(paddingStart, inset + shift, paddingEnd, inset - shift)
  }

  fun render(page: SettingsPage) {
    val o = page.options
    val colors = page.colors
    val currentSize = o.setting(PreferenceKeys.FONT_SIZE)
    val script = o.setting(PreferenceKeys.CONVERSION)
    size.let {
      it.text = context.getString(R.string.unit_number, currentSize)
      it.setTextColor(colors.ink)
    }
    smaller.isEnabled = currentSize > sizes.first()
    larger.isEnabled = currentSize < sizes.last()
    listOf(smaller, larger, font, moreSpacing, morePapers).forEach { colors.paint(it) }
    conversion.setText(if (2 == script) { R.string.reader_simplified } else { R.string.reader_conversion })
    colors.paint(conversion, 0 != script)
    val preset = SpacingPreset(o.setting(PreferenceKeys.LINE_SPACING), o.setting(PreferenceKeys.PARAGRAPH_SPACING), o.setting(PreferenceKeys.LETTER_SPACING))
    presets.forEach { (button, value) -> colors.paint(button, value == preset) }
    quickParchment.isEnabled = !o.flag(PreferenceKeys.E_INK)
    val active = if (o.flag(PreferenceKeys.READING_NIGHT) || o.flag(PreferenceKeys.E_INK)) { null } else { o.paperPreset }
    swatches.forEach { (button, paper) ->
      colors.swatch(button, active == paper, paper.color)
    }
  }
}
