package com.roy.android.reader.modules.reading

import android.animation.RectEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.appcompat.widget.TooltipCompat
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withSave
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.turnModes
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.theme.Palette

internal class PlaybackPage(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val curl = context.readingOption(R.id.curl, R.string.reader_curl)
  val cover = context.readingOption(R.id.cover, R.string.reader_cover)
  private val slide = context.readingOption(R.id.slide, R.string.reader_slide)
  private val arc = context.readingOption(R.id.arc, R.string.reader_arc)
  val scroll = context.readingOption(R.id.scroll, R.string.reader_scroll)
  val instant = context.readingOption(R.id.instant, R.string.reader_none)
  private val automatic = context.readingOption(R.id.automatic, R.string.auto_turn, 14)
  private val speech = context.readingOption(R.id.speech, R.string.speak, 14)
  private val more = context.readingOption(R.id.more, R.string.reader_more, 14)
  private val modes = linkedMapOf(
    curl to Mode.CURL,
    cover to Mode.COVER,
    slide to Mode.SLIDE,
    arc to Mode.ARC,
    scroll to Mode.SCROLL,
    instant to Mode.INSTANT
  )
  private val bounds = modes.mapValues { Rect() }
  private val indicator = Rect()
  private val shape = Path()
  private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  private var motion: ValueAnimator? = null
  private var selected: MaterialButton? = null
  private lateinit var colors: SheetColors

  init {
    addView(context.readingColumn(
      context.readingRow(curl, cover, slide),
      context.readingRow(arc, scroll, instant),
      context.readingRow(automatic, speech, more)
    ))
  }

  var onStartAuto: (() -> Unit)? = null
  var onSpeech: (() -> Unit)? = null
  var onOpenSettings: (() -> Unit)? = null

  fun connect(settings: ReadingContract.ISettings) {
    modes.forEach { (button, mode) ->
      button.run {
        contentDescription = context.getString(turnModes.getValue(mode))
        TooltipCompat.setTooltipText(this, contentDescription)
        setClickAction(1L) { settings.chooseMode(mode) }
      }
    }
    automatic.setClickAction { onStartAuto?.invoke() }
    speech.setClickAction { onSpeech?.invoke() }
    more.setClickAction { onOpenSettings?.invoke() }
  }

  fun render(page: SettingsPage, mode: Mode) {
    cancelMotion()
    colors = page.colors
    selected = modes.entries.first { it.value == mode }.key
    val eink = page.options.flag(PreferenceKeys.E_INK)
    modes.keys.forEach { button ->
      button.isEnabled = !eink
      colors.paint(button, selected === button)
    }
    speech.run {
      setText(if (page.speaking) { R.string.reader_stop_speech } else { R.string.speak })
      contentDescription = context.getString(if (page.speaking) { R.string.speech_stop } else { R.string.speak })
      TooltipCompat.setTooltipText(this, contentDescription)
    }
    page.colors.let { colors ->
      colors.paint(automatic)
      colors.paint(speech, page.speaking)
      colors.paint(more, fill = colors.paper)
    }
  }

  fun selectMode(mode: Mode) {
    val next = modes.entries.first { it.value == mode }.key
    val previous = selected ?: return
    if (previous === next) {
      return
    }
    selected = next
    val target = bounds.getValue(next)
    if (!next.isEnabled || !isShown || !isAttachedToWindow || !isLaidOut || target.isEmpty || !ReaderMotion.enabled(context)) {
      cancelMotion()
      settle()
      return
    }

    // An interrupted slide must start at the visible frame, even between rows.
    val origin = Rect(if (null == motion) { bounds.getValue(previous) } else { indicator })
    cancelMotion()
    indicator.set(origin)
    val transparent = ColorStateList.valueOf(Color.TRANSPARENT)
    modes.keys.forEach { button ->
      button.run {
        isSelected = this === next
        backgroundTintList = transparent
        setTextColor(colors.ink)
      }
    }
    val evaluator = RectEvaluator(indicator)
    val animator = ValueAnimator.ofFloat(0f, 1f)
    motion = animator
    animator.run {
      duration = ReaderMotion.MODE_DURATION
      interpolator = FastOutSlowInInterpolator()
      addUpdateListener {
        evaluator.evaluate(it.animatedFraction, origin, target)
        invalidate()
      }
      doOnEnd {
        motion = null
        settle()
      }
      start()
    }
  }

  private fun cancelMotion() {
    motion?.run {
      removeAllListeners()
      cancel()
    }
    motion = null
  }

  private fun settle() {
    modes.keys.forEach { colors.paint(it, selected === it) }
    invalidate()
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    val target = selected?.let { bounds.getValue(it) }
    val oldTarget = if (null != motion && null != target) { Rect(target) } else { null }
    bounds.forEach { (button, area) ->
      button.getDrawingRect(area)
      offsetDescendantRectToMyCoords(button, area)
      area.top += button.insetTop
      area.bottom -= button.insetBottom
    }
    if (null != oldTarget && oldTarget != target) {
      motion?.end()
    }
  }

  override fun dispatchDraw(canvas: Canvas) {
    if (null == motion) {
      super.dispatchDraw(canvas)
      return
    }
    // Only the fill travels. The native labels, ripples and touch targets stay put.
    val radius = curl.cornerRadius.toFloat()
    fill.color = colors.surface
    bounds.values.forEach { area ->
      canvas.drawRoundRect(area.left.toFloat(), area.top.toFloat(), area.right.toFloat(), area.bottom.toFloat(), radius, radius, fill)
    }
    shape.rewind()
    indicator.run {
      shape.addRoundRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), radius, radius, Path.Direction.CW)
    }
    fill.color = colors.accent
    canvas.drawPath(shape, fill)
    super.dispatchDraw(canvas)
    // Clip the contrasting glyphs to the moving edge, including partial labels.
    val contrast = Palette.contrast(colors.accent)
    canvas.withSave {
      clipPath(shape)
      bounds.forEach { (button, area) ->
        val label = button.layout
        if (null != label && Rect.intersects(indicator, area)) {
          withSave {
            val x = area.left + button.compoundPaddingLeft - button.scrollX
            val y = area.top - button.insetTop + button.baseline - label.getLineBaseline(0) - button.scrollY
            translate(x.toFloat(), y.toFloat())
            val original = label.paint.color
            try {
              label.let {
                it.paint.color = contrast
                it.draw(this)
              }
            } finally {
              label.paint.color = original
            }
          }
        }
      }
    }
  }

  override fun onVisibilityAggregated(isVisible: Boolean) {
    super.onVisibilityAggregated(isVisible)
    if (!isVisible) {
      motion?.end()
    }
  }

  override fun onDetachedFromWindow() {
    motion?.end()
    super.onDetachedFromWindow()
  }
}
