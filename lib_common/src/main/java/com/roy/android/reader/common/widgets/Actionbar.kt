package com.roy.android.reader.common.widgets

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewAnimationUtils
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.descendants
import androidx.core.view.get
import androidx.core.view.size
import androidx.core.widget.doAfterTextChanged
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.databinding.ViewActionbarBinding
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import com.roy.android.reader.common.util.ViewUtils.setNavigationClickAction
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class Actionbar(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ViewActionbarBinding.inflate(LayoutInflater.from(context), this, true)
  private val keyboard = context.getSystemService(InputMethodManager::class.java)
  private var searchId = View.NO_ID
  private var clearText = ""
  private var closeText = ""
  private var touchX = -1
  private var touchY = -1
  private var originX = -1
  private var originY = -1
  private var reveal: Animator? = null
  private var searchFade: ValueAnimator? = null
  private var primary = Color.TRANSPARENT
  private var onPrimary = Color.BLACK
  private var accent = Color.TRANSPARENT
  private var onAccent = Color.BLACK
  private var searchInk: Int? = null
  var animated = true
  var searchOpen = false
    private set
  var onSearchChanged: (String) -> Unit = {}
  var onSearchMode: (Boolean) -> Unit = {}
  var onMenuItemClick: (MenuItem) -> Boolean = { false }
  private var pendingKeyboard = false
  private val showKeyboard = Runnable {
    if (pendingKeyboard && searchOpen && isAttachedToWindow && hasWindowFocus() && views.query.hasFocus()) {
      pendingKeyboard = false
      keyboard?.showSoftInput(views.query, 0)
    }
  }

  init {
    elevation = 4f * resources.displayMetrics.density
    views.toolbar.setMenuClickAction { item ->
      if (searchId == item.itemId) {
        if (!searchOpen && null == reveal) {
          originX = touchX
          originY = touchY
          touchX = -1
          touchY = -1
          transition(true)
        }
        true
      } else {
        onMenuItemClick(item)
      }
    }
    views.query.let { field ->
      field.doAfterTextChanged {
        views.clear.contentDescription = if (it.isNullOrEmpty()) closeText else clearText
        onSearchChanged(it.toString())
      }
      field.setOnEditorActionListener { _, action, event ->
        if (EditorInfo.IME_ACTION_SEARCH == action || KeyEvent.KEYCODE_ENTER == event?.keyCode) {
          hideKeyboard()
          true
        } else {
          false
        }
      }
    }
    views.clear.setClickAction {
      if (views.query.text.isNullOrEmpty()) {
        closeSearch()
      } else {
        views.query.text?.clear()
        focusSearch()
      }
    }
  }

  fun setTitle(value: CharSequence?) {
    views.toolbar.title = value
  }

  fun setSubtitle(value: CharSequence?) {
    views.toolbar.subtitle = value
  }

  fun navigation(@DrawableRes icon: Int, description: String, click: () -> Unit) {
    views.toolbar.let {
      it.setNavigationIcon(icon)
      it.navigationContentDescription = description
      it.setNavigationClickAction { click() }
    }
  }

  fun inflateMenu(@MenuRes menu: Int) {
    views.toolbar.inflateMenu(menu)
  }

  fun enableSearch(@IdRes item: Int, hint: String, clear: String, close: String) {
    searchId = item
    clearText = clear
    closeText = close
    views.clear.contentDescription = close
    views.query.hint = hint
  }

  fun colors(background: Int, foreground: Int, accent: Int = background, onAccent: Int = foreground) {
    primary = background
    onPrimary = foreground
    this.accent = accent
    this.onAccent = onAccent
    setBackgroundColor(background)
    views.toolbar.let { bar ->
      bar.setTitleTextColor(foreground)
      bar.setSubtitleTextColor(foreground)
      bar.setNavigationIconTint(foreground)
      bar.overflowIcon?.mutate()?.setTint(foreground)
      for (index in 0 until bar.menu.size) {
        bar.menu[index].icon?.mutate()?.setTint(foreground)
      }
    }
    resetSearchColor()
  }

  private fun paintSearch(background: Int) {
    views.searchLayer.setBackgroundColor(background)
    // Blending the text colors could make them disappear against the moving background.
    val opaque = ColorUtils.setAlphaComponent(background, 255)
    val foreground = when (background) {
      primary -> onPrimary
      accent  -> onAccent
      else    -> if (4.5 <= ColorUtils.calculateContrast(Color.WHITE, opaque)) Color.WHITE else Color.BLACK
    }
    val hintAlpha = ColorUtils.calculateMinimumAlpha(foreground, opaque, 4.5f)
    views.query.setHintTextColor(ColorUtils.setAlphaComponent(foreground, hintAlpha.coerceAtLeast(184)))
    if (searchInk == foreground) {
      return
    }
    searchInk = foreground
    views.query.let { field ->
      field.setTextColor(foreground)
      field.highlightColor = ColorUtils.setAlphaComponent(foreground, 64)
      // Older platforms draw a null cursor drawable using the current text paint.
      if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
        val cursor = field.textCursorDrawable as? GradientDrawable ?: GradientDrawable().apply {
          setSize((2f * resources.displayMetrics.density).roundToInt(), -1)
        }
        cursor.setColor(foreground)
        field.setTextCursorDrawable(cursor)
        field.textSelectHandle?.mutate()?.setTint(foreground)
        field.textSelectHandleLeft?.mutate()?.setTint(foreground)
        field.textSelectHandleRight?.mutate()?.setTint(foreground)
      }
    }
    views.magnifier.setColorFilter(foreground)
    views.clear.setColorFilter(foreground)
  }

  private fun resetSearchColor() {
    searchFade?.cancel()
    paintSearch(primary)
  }

  private fun fadeSearchTo(target: Int) {
    val current = (views.searchLayer.background as? ColorDrawable)?.color ?: primary
    if (current == target) {
      return
    }
    ValueAnimator.ofArgb(current, target).let { fade ->
      searchFade = fade
      fade.duration = 180L
      fade.interpolator = FastOutSlowInInterpolator()
      fade.addUpdateListener { frame -> paintSearch(frame.animatedValue as Int) }
      fade.doOnEnd {
        if (it === searchFade) {
          searchFade = null
        }
      }
      fade.start()
    }
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    // Toolbar clicks may be posted until after ACTION_UP has been dispatched.
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {
        touchX = event.x.roundToInt()
        touchY = event.y.roundToInt()
      }

      MotionEvent.ACTION_CANCEL                      -> touchX = -1
    }
    return super.dispatchTouchEvent(event)
  }

  fun restoreSearch(query: String, focus: Boolean) {
    if (View.NO_ID == searchId) {
      return
    }
    stopAnimation()
    resetSearchColor()
    views.query.let {
      it.setText(query)
      it.setSelection(query.length)
    }
    searchOpen = true
    onSearchMode(true)
    finishTransition(focus)
  }

  fun handleBack() {
    if (ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) ?: false) {
      hideKeyboard()
    } else {
      closeSearch()
    }
  }

  fun closeSearch() {
    if (searchOpen) {
      transition(false)
    }
  }

  private fun focusSearch() {
    if (views.query.requestFocus()) {
      pendingKeyboard = true
      post(showKeyboard)
    }
  }

  override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
    super.onWindowFocusChanged(hasWindowFocus)
    if (hasWindowFocus && pendingKeyboard) {
      post(showKeyboard)
    }
  }

  private fun hideKeyboard() {
    pendingKeyboard = false
    removeCallbacks(showKeyboard)
    keyboard?.hideSoftInputFromWindow(windowToken, 0)
    views.query.clearFocus()
  }

  private fun transition(open: Boolean) {
    stopAnimation()
    searchOpen = open
    views.clear.visibility = View.INVISIBLE
    views.query.isEnabled = false
    if (!open) {
      hideKeyboard()
    }
    views.searchLayer.visibility = View.VISIBLE
    views.toolbar.visibility = View.VISIBLE
    views.toolbar.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    if (open) {
      onSearchMode(true)
    }
    if (!animated || !isHardwareAccelerated || !isAttachedToWindow || !isLaidOut || 0 == width || 0 == height ||
      (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT && !ValueAnimator.areAnimatorsEnabled())
    ) {
      resetSearchColor()
      finishTransition(open)
      return
    }
    if (originX !in 0..width || originY !in 0..height) {
      // Keyboard activation and restored searches have no touch coordinates.
      val target = views.toolbar.descendants.firstOrNull { searchId == it.id }
      if (null != target && target.isLaidOut) {
        val bounds = Rect()
        target.getDrawingRect(bounds)
        offsetDescendantRectToMyCoords(target, bounds)
        originX = bounds.centerX()
        originY = bounds.centerY()
      } else {
        originX = (width - height / 2).coerceAtLeast(0)
        originY = height / 2
      }
    }
    val x = originX
    val y = originY
    val radius = hypot(max(x, width - x).toDouble(), max(y, height - y).toDouble()).toFloat() + 1f
    val animator = ViewAnimationUtils.createCircularReveal(views.searchLayer, x, y, if (open) 0f else radius, if (open) radius else 0f)
    reveal = animator
    if (open) {
      paintSearch(accent)
    } else {
      fadeSearchTo(accent)
    }
    animator.let {
      it.duration = if (open) 300L else 240L
      it.interpolator = FastOutSlowInInterpolator()
      it.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (animation === reveal) {
            reveal = null
            finishTransition(open)
            if (open) {
              fadeSearchTo(primary)
            } else {
              resetSearchColor()
            }
          }
        }
      })
      it.start()
    }
  }

  private fun finishTransition(focus: Boolean) {
    views.toolbar.visibility = if (searchOpen) View.INVISIBLE else View.VISIBLE
    views.toolbar.importantForAccessibility = if (searchOpen) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
    views.searchLayer.visibility = if (searchOpen) View.VISIBLE else View.INVISIBLE
    views.clear.visibility = if (searchOpen) View.VISIBLE else View.INVISIBLE
    views.query.isEnabled = searchOpen
    if (!searchOpen) {
      views.query.text?.clear()
      onSearchMode(false)
    } else if (focus) {
      focusSearch()
    }
  }

  private fun stopAnimation() {
    val previous = reveal
    reveal = null
    previous?.cancel()
    searchFade?.cancel()
  }

  override fun onDetachedFromWindow() {
    stopAnimation()
    resetSearchColor()
    pendingKeyboard = false
    removeCallbacks(showKeyboard)
    super.onDetachedFromWindow()
  }
}
