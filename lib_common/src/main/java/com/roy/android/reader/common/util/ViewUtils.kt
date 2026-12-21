package com.roy.android.reader.common.util

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.DialogInterface
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.ColorUtils
import com.roy.android.reader.common.R
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.abs

object ViewUtils {
  const val CLICK_INTERVAL = 200L
  private const val REVEAL_ALPHA = 51 // 20% of 255
  private const val DEFAULT_DURATION = 600L
  private const val DEFAULT_STYLE_ANIMATION_DURATION = 180L

  private val numberAnimators = WeakHashMap<TextView, ValueAnimator>()
  private val textSizeAnimators = WeakHashMap<TextView, ValueAnimator>()
  private val textColorAnimators = WeakHashMap<TextView, ValueAnimator>()
  private val highlightBlinkAnimators = WeakHashMap<View, ValueAnimator>()
  private val numberTextStyles = WeakHashMap<TextView, TextStyle>()

  @ColorInt
  fun revealTint(@ColorInt color: Int) = ColorUtils.setAlphaComponent(color, REVEAL_ALPHA)

  fun EditText.centerInputText(verticalPadding: Int = (paddingTop + paddingBottom) / 2) {
    gravity = Gravity.START or Gravity.CENTER_VERTICAL
    includeFontPadding = false
    setPaddingRelative(paddingStart, verticalPadding, paddingEnd, verticalPadding)
  }

  fun TextView.setNumberText(text: String, duration: Long = DEFAULT_DURATION) {
    this.setNumberText(text, "", "", duration)
  }

  fun TextView.setNumberText(text: String, prefix: String, suffix: String, duration: Long = DEFAULT_DURATION) {
    this.setNumberText(text, prefix, suffix, duration, null, null)
  }

  fun TextView.setNumberText(
    text: String,
    duration: Long,
    @ColorInt animatingTextColor: Int,
    animatingTextSizePx: Float
  ) {
    val textView = this
    val previousStyle = numberTextStyles[textView]
    numberAnimators.remove(textView)?.cancel()
    val originalStyle = previousStyle ?: TextStyle(
      textColor = textView.currentTextColor,
      textSizePx = textView.textSize
    )
    this.setNumberText(
      text,
      "",
      "",
      duration,
      onAnimationStart = {
        numberTextStyles[textView] = originalStyle
        textView.let {
          it.setTextColorAnimated(animatingTextColor)
          it.setTextSizeAnimated(animatingTextSizePx)
        }
      },
      onAnimationFinish = {
        val targetStyle = numberTextStyles[textView] ?: originalStyle
        textView.let {
          it.setTextColorAnimated(targetStyle.textColor)
          it.setTextSizeAnimated(targetStyle.textSizePx)
        }
      }
    )
  }

  fun TextView.setTextSizeAnimated(
    targetTextSizePx: Float,
    duration: Long = DEFAULT_STYLE_ANIMATION_DURATION
  ) {
    val textView = this
    val currentTextSizePx = textView.textSize
    textSizeAnimators.remove(textView)?.cancel()
    if (0L >= duration || 0.01F > abs(currentTextSizePx - targetTextSizePx)) {
      textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetTextSizePx)
      return
    }
    ValueAnimator.ofFloat(currentTextSizePx, targetTextSizePx).also { animator ->
      animator.duration = duration
      animator.interpolator = AccelerateDecelerateInterpolator()
      animator.addUpdateListener { valueAnimator ->
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, valueAnimator.animatedValue as Float)
      }
      animator.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (textSizeAnimators[textView] === animator) {
            textSizeAnimators.remove(textView)
          }
        }
      })
      textSizeAnimators[textView] = animator
      animator.start()
    }
  }

  fun TextView.setTextColorAnimated(
    @ColorInt targetTextColor: Int,
    duration: Long = DEFAULT_STYLE_ANIMATION_DURATION
  ) {
    val textView = this
    val currentTextColor = textView.currentTextColor
    textColorAnimators.remove(textView)?.cancel()
    if (0L >= duration || currentTextColor == targetTextColor) {
      textView.setTextColor(targetTextColor)
      return
    }
    ValueAnimator.ofArgb(currentTextColor, targetTextColor).also { animator ->
      animator.duration = duration
      animator.interpolator = AccelerateDecelerateInterpolator()
      animator.addUpdateListener { valueAnimator ->
        textView.setTextColor(valueAnimator.animatedValue as Int)
      }
      animator.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (textColorAnimators[textView] === animator) {
            textColorAnimators.remove(textView)
          }
        }
      })
      textColorAnimators[textView] = animator
      animator.start()
    }
  }

  fun View.highlightBlink(
    colorBeg: Int,
    colorEnd: Int,
    duration: Long,
    times: Int
  ) {
    highlightBlinkAnimators.remove(this)?.cancel()
    setBackgroundColor(colorBeg)
    if (0L >= duration || 0 >= times || colorBeg == colorEnd) {
      return
    }

    val colors = IntArray(times * 2 + 1) { index ->
      if (0 == index % 2) { colorBeg } else { colorEnd }
    }
    ValueAnimator.ofArgb(*colors).apply {
      this.duration = duration
      this.interpolator = AccelerateDecelerateInterpolator()
      this.addUpdateListener { animator ->
        this@highlightBlink.setBackgroundColor(animator.animatedValue as Int)
      }
      this.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (highlightBlinkAnimators[this@highlightBlink] === animation) {
            highlightBlinkAnimators.remove(this@highlightBlink)
          }
        }
      })
      highlightBlinkAnimators[this@highlightBlink] = this
      this.start()
    }
  }

  fun View.setClickAction(callback: View.OnClickListener) {
    setClickAction(CLICK_INTERVAL, callback)
  }

  fun View.setClickAction(duration: Long, callback: View.OnClickListener) {
    setOnClickListener(clickListener(ClickInterval(duration), callback))
  }

  fun View.setClickAction(itemKey: String, callback: View.OnClickListener) {
    // Selection changes can rebind the clicked row immediately. Only a different item gets a new interval.
    val previous = getTag(R.id.item_click_interval) as? ClickInterval
    val interval = previous?.takeIf { itemKey == it.itemKey } ?: ClickInterval(CLICK_INTERVAL, itemKey).also {
      setTag(R.id.item_click_interval, it)
    }
    setOnClickListener(clickListener(interval, callback))
  }

  fun View.clearClickAction() {
    setTag(R.id.item_click_interval, null)
    setOnClickListener(null)
  }

  fun PopupMenu.setMenuClickAction(callback: (MenuItem) -> Boolean) {
    val action = menuAction(callback)
    setOnMenuItemClickListener { action(it) }
  }

  fun AlertDialog.Builder.setSingleChoiceAction(items: Array<String>, selected: Int, callback: DialogInterface.OnClickListener): AlertDialog.Builder {
    val interval = ClickInterval(CLICK_INTERVAL)
    return setSingleChoiceItems(items, selected) { dialog, index ->
      if (interval.accept()) {
        callback.onClick(dialog, index)
      }
    }
  }

  private fun clickListener(interval: ClickInterval, callback: View.OnClickListener): View.OnClickListener {
    return View.OnClickListener { view ->
      if (interval.accept()) {
        callback.onClick(view)
      } else if (view is CompoundButton && view !is RadioButton) {
        // CompoundButton toggles before delivering the click, even when the action is suppressed.
        view.isChecked = !view.isChecked
      }
    }
  }

  private fun menuAction(callback: (MenuItem) -> Boolean): (MenuItem) -> Boolean {
    val intervals = mutableMapOf<Int, ClickInterval>()
    return { item ->
      val interval = intervals.getOrPut(item.itemId) { ClickInterval(CLICK_INTERVAL) }
      !interval.accept() || callback(item)
    }
  }

  private class ClickInterval(private val duration: Long, val itemKey: String? = null) {
    private var lastClickTime: Long? = null

    fun accept(): Boolean {
      val now = SystemClock.elapsedRealtime()
      val previous = lastClickTime
      if (null != previous && 0L < duration && duration > now - previous) {
        return false
      }
      lastClickTime = now
      return true
    }
  }

  private fun TextView.setNumberText(
    text: String,
    prefix: String,
    suffix: String,
    duration: Long,
    onAnimationStart: (() -> Unit)?,
    onAnimationFinish: (() -> Unit)?
  ) {
    val textView = this
    val finalText = formatNumberText(prefix, text, suffix)
    val numBeg = textView.text?.toString()?.trim()?.removeSurroundingText(prefix, suffix)?.toFloatOrNull()
    val numEnd = text.trim().toFloatOrNull()
    numberAnimators.remove(textView)?.cancel()

    if (null == numBeg || null == numEnd || 0L >= duration) {
      textView.text = finalText
      return
    }

    if (numBeg == numEnd) {
      textView.text = finalText
      return
    }

    val fractionDigits = text.fractionDigits()
    onAnimationStart?.invoke()
    ValueAnimator.ofFloat(numBeg, numEnd).apply {
      this.duration = duration
      this.interpolator = LinearInterpolator()
      this.addUpdateListener { animator ->
        textView.text = formatNumberText(prefix, (animator.animatedValue as Float).formatNumber(fractionDigits), suffix)
      }
      this.addListener(object : AnimatorListenerAdapter() {
        private var canceled = false

        override fun onAnimationCancel(animation: Animator) {
          this.canceled = true
        }

        override fun onAnimationEnd(animation: Animator) {
          numberAnimators.remove(textView)
          if (!canceled) {
            textView.text = finalText
          }
          onAnimationFinish?.invoke()
        }
      })
      numberAnimators[textView] = this
      this.start()
    }
  }

  private fun formatNumberText(prefix: String, numberText: String, suffix: String): String {
    return String.format(Locale.US, "%s%s%s", prefix, numberText, suffix)
  }

  private fun String.removeSurroundingText(prefix: String, suffix: String): String {
    var numberText = this
    if (prefix.isNotEmpty() && numberText.startsWith(prefix)) {
      numberText = numberText.substring(prefix.length)
    }
    if (suffix.isNotEmpty() && numberText.endsWith(suffix)) {
      numberText = numberText.substring(0, numberText.length - suffix.length)
    }
    return numberText.trim()
  }

  private fun String.fractionDigits(): Int {
    val pointIndex = indexOf('.')
    return if (0 <= pointIndex) { length - pointIndex - 1 } else { 0 }
  }

  private fun Float.formatNumber(fractionDigits: Int): String {
    return if (0 >= fractionDigits) {
      String.format(Locale.US, "%.0f", this)
    } else {
      String.format(Locale.US, "%.${fractionDigits}f", this)
    }
  }

  private data class TextStyle(
    val textColor: Int,
    val textSizePx: Float
  )

}
