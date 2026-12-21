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
import android.text.InputType
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.descendants
import androidx.core.view.get
import androidx.core.view.size
import androidx.core.widget.doAfterTextChanged
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.appbar.MaterialToolbar
import com.roy.android.reader.common.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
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

  private val toolbar = MaterialToolbar(context).apply {
    this.id = R.id.toolbar
    setBackgroundColor(Color.TRANSPARENT)
    setTitleTextAppearance(context, R.style.ReaderBarTitle)
    setSubtitleTextAppearance(context, R.style.ReaderBarSubtitle)
  }
  private val searchLayer = LinearLayout(context).apply {
    this.id = R.id.search_layer
    this.orientation = LinearLayout.HORIZONTAL
    this.gravity = Gravity.CENTER_VERTICAL
    this.isClickable = true
    this.visibility = INVISIBLE
  }
  private val magnifier = ImageView(context).apply {
    this.id = R.id.magnifier
    this.scaleType = ImageView.ScaleType.CENTER
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    setImageResource(R.drawable.ic_bar_search)
  }
  private val query = AppCompatEditText(context).apply {
    this.id = R.id.query
    this.background = null
    this.textSize = 16f
    this.inputType = InputType.TYPE_CLASS_TEXT
    this.imeOptions = EditorInfo.IME_ACTION_SEARCH
    this.isSaveEnabled = false
    setSingleLine()
  }
  private val clearButton = AppCompatImageButton(context).apply {
    this.id = R.id.clear
    this.visibility = INVISIBLE
    setImageResource(R.drawable.ic_bar_close)
    val value = TypedValue()
    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
      setBackgroundResource(value.resourceId)
    }
  }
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
    if (pendingKeyboard && searchOpen && isAttachedToWindow && hasWindowFocus() && query.hasFocus()) {
      pendingKeyboard = false
      keyboard?.showSoftInput(query, 0)
    }
  }

  init {
    elevation = 4.dpf
    val size = 48.dpi
    searchLayer.let {
      it.addView(magnifier, size, size)
      it.addView(query, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
      it.addView(clearButton, LinearLayout.LayoutParams(size, size).apply { this.marginEnd = 4.dpi })
    }
    addView(toolbar, MATCH_PARENT, 56.dpi)
    addView(searchLayer, MATCH_PARENT, 56.dpi)
    toolbar.setMenuClickAction { item ->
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
    query.let { field ->
      field.doAfterTextChanged {
        clearButton.contentDescription = if (it.isNullOrEmpty()) closeText else clearText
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
    clearButton.setClickAction {
      if (query.text.isNullOrEmpty()) {
        closeSearch()
      } else {
        query.text?.clear()
        focusSearch()
      }
    }
  }

  fun setTitle(value: CharSequence?) {
    toolbar.title = value
  }

  fun setSubtitle(value: CharSequence?) {
    toolbar.subtitle = value
  }

  fun navigation(@DrawableRes icon: Int, description: String, click: () -> Unit) {
    toolbar.let {
      it.setNavigationIcon(icon)
      it.navigationContentDescription = description
      it.setNavigationClickAction { click() }
    }
  }

  fun inflateMenu(@MenuRes menu: Int) {
    toolbar.inflateMenu(menu)
  }

  fun enableSearch(@IdRes item: Int, hint: String, clear: String, close: String) {
    searchId = item
    clearText = clear
    closeText = close
    clearButton.contentDescription = close
    query.hint = hint
  }

  fun colors(background: Int, foreground: Int, accent: Int = background, onAccent: Int = foreground) {
    primary = background
    onPrimary = foreground
    this.accent = accent
    this.onAccent = onAccent
    setBackgroundColor(background)
    toolbar.let { bar ->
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
    searchLayer.setBackgroundColor(background)
    // Blending the text colors could make them disappear against the moving background.
    val opaque = ColorUtils.setAlphaComponent(background, 255)
    val foreground = when (background) {
      primary -> onPrimary
      accent  -> onAccent
      else    -> if (4.5 <= ColorUtils.calculateContrast(Color.WHITE, opaque)) Color.WHITE else Color.BLACK
    }
    val hintAlpha = ColorUtils.calculateMinimumAlpha(foreground, opaque, 4.5f)
    query.setHintTextColor(ColorUtils.setAlphaComponent(foreground, hintAlpha.coerceAtLeast(184)))
    if (searchInk == foreground) {
      return
    }
    searchInk = foreground
    query.let { field ->
      field.setTextColor(foreground)
      field.highlightColor = ColorUtils.setAlphaComponent(foreground, 64)
      // Older platforms draw a null cursor drawable using the current text paint.
      if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
        val cursor = field.textCursorDrawable as? GradientDrawable ?: GradientDrawable().apply {
          setSize(2.dpi, -1)
        }
        cursor.setColor(foreground)
        field.setTextCursorDrawable(cursor)
        field.textSelectHandle?.mutate()?.setTint(foreground)
        field.textSelectHandleLeft?.mutate()?.setTint(foreground)
        field.textSelectHandleRight?.mutate()?.setTint(foreground)
      }
    }
    magnifier.setColorFilter(foreground)
    clearButton.setColorFilter(foreground)
  }

  private fun resetSearchColor() {
    searchFade?.cancel()
    paintSearch(primary)
  }

  private fun fadeSearchTo(target: Int) {
    val current = (searchLayer.background as? ColorDrawable)?.color ?: primary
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
    this.query.let {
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
    if (query.requestFocus()) {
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
    query.clearFocus()
  }

  private fun transition(open: Boolean) {
    stopAnimation()
    searchOpen = open
    clearButton.visibility = View.INVISIBLE
    query.isEnabled = false
    if (!open) {
      hideKeyboard()
    }
    searchLayer.visibility = View.VISIBLE
    toolbar.visibility = View.VISIBLE
    toolbar.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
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
      val target = toolbar.descendants.firstOrNull { searchId == it.id }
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
    val animator = ViewAnimationUtils.createCircularReveal(searchLayer, x, y, if (open) 0f else radius, if (open) radius else 0f)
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
    toolbar.visibility = if (searchOpen) View.INVISIBLE else View.VISIBLE
    toolbar.importantForAccessibility = if (searchOpen) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
    searchLayer.visibility = if (searchOpen) View.VISIBLE else View.INVISIBLE
    clearButton.visibility = if (searchOpen) View.VISIBLE else View.INVISIBLE
    query.isEnabled = searchOpen
    if (!searchOpen) {
      query.text?.clear()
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
