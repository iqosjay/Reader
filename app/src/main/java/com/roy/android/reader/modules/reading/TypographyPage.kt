package com.roy.android.reader.modules.reading

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.TooltipCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.databinding.ReadingTypographyBinding
import com.roy.android.reader.modules.settings.FontActivity
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.settings.paperPreset
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.repo
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal data class SpacingPreset(val leading: Int, val paragraph: Int, val letter: Int) {
  fun applyTo(options: Options) = options.change("leading", leading).change("paragraph", paragraph).change("letter", letter)
}

internal class TypographyPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ReadingTypographyBinding.inflate(LayoutInflater.from(context), this, true)
  private val presets = views.run {
    linkedMapOf(
      tighter to SpacingPreset(4, 4, 0),
      normal to SpacingPreset(8, 8, 0),
      loose to SpacingPreset(12, 16, 0),
      wider to SpacingPreset(18, 16, 0),
      spread to SpacingPreset(8, 8, 12)
    )
  }
  private val swatches = views.run {
    linkedMapOf(
      quickParchment to ReadingPaper.PARCHMENT,
      white to ReadingPaper.WHITE,
      night to ReadingPaper.NIGHT,
      sage to ReadingPaper.SAGE,
      oled to ReadingPaper.OLED
    )
  }
  private val sizes = settings.getValue("size").values

  fun connect(host: AppCompatActivity, openPanel: (ReadingPanel) -> Unit) {
    val repo = host.repo
    views.run {
      smaller.centerSizeLabel()
      larger.centerSizeLabel()
      smaller.setClickAction { resize(-2) }
      larger.setClickAction { resize(2) }
      font.setClickAction { FontActivity.open(host) }
      conversion.setClickAction {
        host.lifecycleScope.launch { host.chooseSetting("conversion") }
      }
      moreSpacing.setClickAction { openPanel(ReadingPanel.SPACING) }
      morePapers.setClickAction { openPanel(ReadingPanel.THEME) }
    }
    presets.forEach { (button, preset) ->
      button.setClickAction { repo.configure(preset.applyTo(repo.options.value)) }
    }
    swatches.forEach { (button, preset) ->
      TooltipCompat.setTooltipText(button, button.contentDescription)
      button.setClickAction { repo.configure(repo.options.value.withPaper(preset.ordinal)) }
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

  private fun resize(delta: Int) {
    context.repo.let {
      val size = it.options.value.setting("size") + delta
      if (size in sizes) {
        it.configure("size", size)
      }
    }
  }

  fun render(page: SettingsPage) {
    val o = page.options
    val colors = page.colors
    val currentSize = o.setting("size")
    val script = o.setting("conversion")
    views.run {
      size.let {
        it.text = context.getString(R.string.unit_number, currentSize)
        it.setTextColor(colors.ink)
      }
      smaller.isEnabled = currentSize > sizes.first()
      larger.isEnabled = currentSize < sizes.last()
      listOf(smaller, larger, font, moreSpacing, morePapers).forEach { colors.paint(it) }
      conversion.setText(if (2 == script) R.string.reader_simplified else R.string.reader_conversion)
      colors.paint(conversion, 0 != script)
    }
    val preset = SpacingPreset(o.setting("leading"), o.setting("paragraph"), o.setting("letter"))
    presets.forEach { (button, value) -> colors.paint(button, value == preset) }
    views.quickParchment.isEnabled = !o.flag("eink")
    val active = if (o.flag("readingNight") || o.flag("eink")) null else o.paperPreset
    swatches.forEach { (button, paper) ->
      colors.swatch(button, active == paper, paper.color)
    }
  }
}
