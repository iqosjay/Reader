package com.roy.android.reader.common.widgets

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.centerInputText
import com.roy.android.reader.common.util.ViewUtils.revealTint
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

// The live bar and the theme overlay share geometry without sharing any views or callbacks.
internal class ActionbarContent(private val context: Context, navigation: ImageView, private val trailing: ImageView) {
  val titleInset = 72.dpi
  private val title = label(R.style.ReaderBarTitle)
  private val subtitle = label(R.style.ReaderBarSubtitle)

  // The navigation icon stays live while just the words and right-hand action slide away.
  val contents = LinearLayout(context).apply {
    this.gravity = Gravity.CENTER_VERTICAL
    this.orientation = LinearLayout.HORIZONTAL
    this.setPaddingRelative(titleInset, 0, 8.dpi, 0)
    val labels = LinearLayout(context).apply {
      this.orientation = LinearLayout.VERTICAL
      this.setPaddingRelative(0, 0, 12.dpi, 0)
      this.addView(title, MATCH_PARENT, WRAP_CONTENT)
      this.addView(subtitle, MATCH_PARENT, WRAP_CONTENT)
    }
    this.addView(labels, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    this.addView(trailing, 48.dpi, 48.dpi)
  }
  val toolbar = FrameLayout(context).apply {
    this.addView(contents, MATCH_PARENT, MATCH_PARENT)
    this.addView(navigation, FrameLayout.LayoutParams(48.dpi, 48.dpi, Gravity.START or Gravity.CENTER_VERTICAL).apply {
      this.marginStart = 8.dpi
    })
  }

  private fun label(appearance: Int) = TextView(context).apply {
    this.maxLines = 1
    this.ellipsize = TextUtils.TruncateAt.END
    this.includeFontPadding = false
    this.setTextAppearance(appearance)
  }

  fun bind(owner: ActionbarState, detail: CharSequence?, foreground: Int, drawable: Drawable?) {
    title.let {
      it.text = owner.title
      it.setTextColor(foreground)
    }
    subtitle.let {
      it.text = detail
      it.isVisible = !detail.isNullOrEmpty()
      it.setTextColor(foreground)
    }
    trailing.let {
      it.isVisible = null != owner.action
      it.isEnabled = owner.actionEnabled
      it.alpha = if (owner.actionEnabled) { 1f } else { .38f }
      if (null != drawable) {
        it.setImageDrawable(drawable)
      } else {
        it.setImageResource(owner.action?.icon ?: 0)
      }
      it.setColorFilter(foreground)
    }
  }
}

class Actionbar(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private var page: ActionbarState? = null
  private var popup: PopupMenu? = null
  private val arrow = MenuDrawable()
  private val navigation = button().apply {
    this.setImageDrawable(arrow)
  }
  private val trailing = button()
  private val normal = ActionbarContent(context, navigation, trailing)
  private val contents = normal.contents
  private val toolbar = normal.toolbar.apply { this.id = R.id.toolbar }
  private val previous = ImageView(context).apply {
    this.isVisible = false
    this.scaleType = ImageView.ScaleType.FIT_XY
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }
  private var outgoing: MenuDrawable.Icon? = null
  private var outgoingWithoutNavigation = false
  private var direction = 1f
  private var interactive = false
  private val slide = 24.dpf

  private fun button() = AppCompatImageButton(context).apply {
    this.scaleType = ImageView.ScaleType.CENTER
    this.setPadding(0, 0, 0, 0)
    val value = TypedValue()
    if (context.theme.resolveAttribute(androidx.appcompat.R.attr.selectableItemBackgroundBorderless, value, true)) {
      this.setBackgroundResource(value.resourceId)
    }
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
    this.setImageResource(R.drawable.ic_bar_search)
  }
  private val query = AppCompatEditText(context).apply {
    this.id = R.id.query
    this.background = null
    this.textSize = 16f
    this.inputType = InputType.TYPE_CLASS_TEXT
    this.imeOptions = EditorInfo.IME_ACTION_SEARCH
    this.isSaveEnabled = false
    this.setSingleLine()
    this.centerInputText(verticalPadding = 0)
  }
  private val clearButton = AppCompatImageButton(context).apply {
    this.id = R.id.clear
    this.visibility = INVISIBLE
    this.setImageResource(R.drawable.ic_bar_close)
    val value = TypedValue()
    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
      this.setBackgroundResource(value.resourceId)
    }
  }
  private val keyboard = context.getSystemService(InputMethodManager::class.java)
  private var clearText = ""
  private var closeText = ""
  private var touch: Point? = null
  private var revealOffset: Point? = null
  private val keepsNavigation get() = null != page?.searchBackDescription
  private val drawerMenu get() = !searchOpen && MenuDrawable.Icon.MENU == page?.navigation?.icon
  private val drawerVisible get() = drawerMenu && 0f < (page?.drawerOffset ?: 0f)
  private val navigationIcon get() = if (searchOpen && keepsNavigation) {
    MenuDrawable.Icon.BACK
  } else {
    page?.navigation?.icon ?: MenuDrawable.Icon.BACK
  }
  private var reveal: Animator? = null
  private var preparingReveal: OneShotPreDrawListener? = null
  private val searchTransitionActive get() = null != preparingReveal || null != reveal
  private val startPreparedReveal = Runnable {
    if (null != preparingReveal) {
      preparingReveal = null
      searchLayer.clipBounds = null
      animateSearch(open = true)
    }
  }
  private var searchFade: ValueAnimator? = null
  private var primary = Color.TRANSPARENT
  private var onPrimary = Color.BLACK
  private var accent = Color.TRANSPARENT
  private var onAccent = Color.BLACK
  private var searchTint = Color.TRANSPARENT
  private var searchInk: Int? = null
  private val animated get() = page?.animated ?: false
  private var searchOpen = false
  private var pendingKeyboard = false
  private val showKeyboard = Runnable {
    if (pendingKeyboard && searchOpen && isAttachedToWindow && hasWindowFocus() && query.hasFocus()) {
      pendingKeyboard = false
      keyboard?.showSoftInput(query, 0)
    }
  }

  init {
    isSaveFromParentEnabled = false
    val size = 48.dpi
    searchLayer.let {
      it.addView(magnifier, size, size)
      it.addView(query, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
      it.addView(clearButton, LinearLayout.LayoutParams(size, size).apply { this.marginEnd = 4.dpi })
    }
    toolbar.let {
      it.addView(searchLayer, MATCH_PARENT, MATCH_PARENT)
      it.addView(previous, MATCH_PARENT, MATCH_PARENT)
    }
    addView(toolbar, MATCH_PARENT, MATCH_PARENT)
    query.let { field ->
      field.doAfterTextChanged {
        clearButton.contentDescription = if (it.isNullOrEmpty()) { closeText } else { clearText }
        page?.let { owner ->
          owner.searchText = it.toString()
          owner.onSearchChanged?.invoke(owner.searchText)
        }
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
  }

  // A click on one page must not debounce the same physical button on the next page.
  private fun bindActions() {
    navigation.setClickAction {
      if (interactive) {
        if (searchOpen && keepsNavigation) {
          closeSearch()
        } else if (!searchTransitionActive && !searchOpen) {
          page?.navigation?.onClick?.invoke()
        }
      }
    }
    trailing.setClickAction { performAction() }
    clearButton.setClickAction {
      if (!interactive) {
        return@setClickAction
      }
      if (query.text.isNullOrEmpty()) {
        closeSearch()
      } else {
        query.text?.clear()
        focusSearch()
      }
    }
  }

  private fun performAction() {
    val owner = page ?: return
    val action = owner.action ?: return
    if (!interactive || !owner.actionEnabled || drawerVisible) {
      return
    }
    when {
      null != owner.search -> if (!searchOpen && !searchTransitionActive) {
        revealOffset = touch
        touch = null
        transition(true)
      }
      0 != action.menu     -> {
        popup?.dismiss()
        popup = PopupMenu(context, trailing, Gravity.END).also { menu ->
          menu.inflate(action.menu)
          menu.setMenuClickAction { item ->
            interactive && page === owner && (action.onItem?.invoke(item) ?: false)
          }
          menu.setOnDismissListener {
            if (popup === menu) {
              popup = null
            }
          }
          menu.show()
        }
      }
      else                 -> action.onClick?.invoke(trailing)
    }
  }

  private fun updateDrawer() {
    if (drawerMenu && null == outgoing) {
      updateNavigation(false)
    }
  }

  private fun updateNavigation(animate: Boolean, revealing: Boolean = searchTransitionActive) {
    val owner = page ?: return
    val nav = owner.navigation
    navigation.let {
      it.id = if (MenuDrawable.Icon.MENU == nav?.icon) { owner.menuButtonId } else { View.NO_ID }
      it.contentDescription = when {
        searchOpen && keepsNavigation -> owner.searchBackDescription
        drawerVisible                 -> owner.drawerCloseDescription ?: nav?.description
        else                          -> nav?.description
      }
      it.isVisible = null != nav && (keepsNavigation || !searchOpen || revealing)
    }
    if (null != outgoing) {
      return
    }
    if (drawerVisible) {
      arrow.setTransition(MenuDrawable.Icon.MENU, MenuDrawable.Icon.BACK, owner.drawerOffset)
    } else if (!animate || arrow.icon != navigationIcon) {
      arrow.setIcon(navigationIcon, animate)
    }
  }

  private fun update() {
    val owner = page ?: return
    val action = owner.action
    updateNavigation(interactive && owner.animated)
    trailing.let {
      it.id = action?.id ?: View.NO_ID
      it.contentDescription = action?.description
      // TooltipCompat installs its own long-click listener on older devices.
      val longClick = action?.onLongClick
      if (null != longClick) {
        TooltipCompat.setTooltipText(it, null)
        it.setOnLongClickListener { anchor ->
          if (interactive && owner.actionEnabled && page === owner && action === owner.action) {
            longClick(anchor)
          }
          true
        }
      } else {
        it.setOnLongClickListener(null)
        it.isLongClickable = false
        TooltipCompat.setTooltipText(it, action?.description)
      }
    }
    owner.colors.let {
      primary = it.primary
      onPrimary = it.onPrimary
      accent = it.accent
      onAccent = it.onAccent
      // Composite once so the previous title cannot show through the reveal.
      searchTint = ColorUtils.compositeColors(revealTint(accent), primary)
    }
    setBackgroundColor(primary)
    normal.bind(owner, owner.subtitle, onPrimary, action?.drawable)
    arrow.iconColor = onPrimary
    if (!searchTransitionActive && null == searchFade) {
      paintSearch(primary)
    }
  }

  private fun bind(owner: ActionbarState) {
    unbind()
    touch = null
    revealOffset = null
    clearText = owner.search?.clear.orEmpty()
    closeText = owner.search?.close.orEmpty()
    query.let {
      it.hint = owner.search?.hint
      // Restore silently: the previous and next presenters can both be STARTED here.
      it.setText(owner.searchText)
      it.setSelection(it.length())
    }
    page = owner
    owner.let {
      it.changed = ::update
      it.drawerChanged = ::updateDrawer
      it.back = ::handleBack
      searchOpen = it.searchOpen
    }
    magnifier.isVisible = !keepsNavigation
    searchLayer.setPaddingRelative(if (keepsNavigation) { normal.titleInset } else { 0 }, 0, 0, 0)
    // Keep the live arrow above both the full-width reveal and the outgoing snapshot.
    if (keepsNavigation || !searchOpen) {
      navigation.bringToFront()
    } else {
      searchLayer.bringToFront()
      previous.bringToFront()
    }
    bindActions()
    update()
    finishTransition(focus = false, notifyClose = false)
  }

  private fun unbind() {
    suspendInput()
    trailing.let {
      TooltipCompat.setTooltipText(it, null)
      it.setOnLongClickListener(null)
      it.isLongClickable = false
      it.setImageDrawable(null)
    }
    page?.let {
      it.changed = null
      it.drawerChanged = null
      it.back = null
    }
    page = null
  }

  fun suspendInput() {
    interactive = false
    cancelPendingInputEvents()
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    popup?.dismiss()
    popup = null
    settleSearch()
    arrow.jumpToCurrentState()
    trailing.drawable?.jumpToCurrentState()
    if (query.hasFocus() || pendingKeyboard) {
      hideKeyboard()
    }
  }

  fun resumeInput() {
    val owner = page ?: return
    interactive = true
    if (drawerVisible) {
      updateDrawer()
    }
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_AUTO
    if (owner.requestKeyboard && searchOpen) {
      owner.requestKeyboard = false
      focusSearch()
    }
  }

  fun show(owner: ActionbarState) {
    clearTransition()
    if (page !== owner) {
      bind(owner)
    }
    updateNavigation(false)
  }

  fun release() {
    unbind()
    clearTransition()
    arrow.jumpToCurrentState()
    query.text?.clear()
  }

  fun prepare(owner: ActionbarState, forward: Boolean) {
    outgoingWithoutNavigation = searchOpen && !keepsNavigation
    outgoing = if (drawerVisible) { MenuDrawable.Icon.BACK } else { navigationIcon }
    direction = if (forward != (LAYOUT_DIRECTION_RTL == layoutDirection)) { 1f } else { -1f }
    val hideNavigation = owner.searchOpen && null == owner.searchBackDescription
    val old = when {
      hideNavigation -> toolbar
      searchOpen     -> searchLayer
      else           -> contents
    }
    if (0 < width && 0 < height) {
      val snapshot = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(snapshot)
      canvas.translate(old.left.toFloat(), old.top.toFloat())
      old.draw(canvas)
      previous.let {
        it.setImageBitmap(snapshot)
        it.isVisible = true
      }
    }
    bind(owner)
    progress(0f)
  }

  fun progress(fraction: Float) {
    val start = outgoing ?: return
    arrow.setTransition(start, navigationIcon, fraction)
    val distance = slide * direction
    previous.let {
      it.alpha = 1f - fraction
      it.translationX = -distance * fraction
    }
    val current = if (searchOpen) { searchLayer } else { contents }
    current.let {
      it.alpha = fraction
      it.translationX = distance * (1f - fraction)
    }
    navigation.alpha = if (outgoingWithoutNavigation) { fraction } else { 1f }
  }

  private fun clearTransition() {
    outgoing = null
    previous.let {
      it.setImageDrawable(null)
      it.isVisible = false
    }
    contents.let {
      it.alpha = 1f
      it.translationX = 0f
    }
    searchLayer.let {
      it.alpha = 1f
      it.translationX = 0f
    }
    navigation.alpha = 1f
  }

  private fun paintSearch(background: Int) {
    searchLayer.setBackgroundColor(background)
    // Blending the text colors could make them disappear against the moving background.
    val opaque = ColorUtils.setAlphaComponent(background, 255)
    val foreground = when (background) {
      primary -> onPrimary
      accent  -> onAccent
      else    -> if (4.5 <= ColorUtils.calculateContrast(Color.WHITE, opaque)) { Color.WHITE } else { Color.BLACK }
    }
    val hintAlpha = ColorUtils.calculateMinimumAlpha(foreground, opaque, 4.5f)
    query.setHintTextColor(ColorUtils.setAlphaComponent(foreground, hintAlpha.coerceAtLeast(184)))
    if (keepsNavigation) {
      // The leading icon is the last part reached by the circle and the first uncovered on close.
      arrow.iconColor = if (searchOpen && !searchTransitionActive) { foreground } else { onPrimary }
    }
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
          this.setSize(2.dpi, -1)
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
    if (!interactive) {
      return true
    }
    touch = null
    if (MotionEvent.ACTION_UP == event.actionMasked && !searchOpen && null != page?.search && trailing.isShown) {
      val bounds = searchButtonBounds()
      val x = event.x.roundToInt()
      val y = event.y.roundToInt()
      val dx = x - bounds.centerX()
      val dy = y - bounds.centerY()
      val icon = trailing.drawable
      // Keep taps on the glyph. Tapping the larger touch target should reveal from the icon, not empty padding.
      if (null != icon && 2 * abs(dx) < icon.intrinsicWidth && 2 * abs(dy) < icon.intrinsicHeight) {
        touch = Point(dx, dy)
      }
    }
    val handled = super.dispatchTouchEvent(event)
    // View may post performClick after ACTION_UP. Do not reuse a missed tap for a keyboard click.
    touch?.let { point ->
      post {
        if (touch === point) {
          touch = null
        }
      }
    }
    return handled
  }

  private fun searchButtonBounds() = Rect().also { bounds ->
    trailing.getDrawingRect(bounds)
    offsetDescendantRectToMyCoords(trailing, bounds)
  }

  private fun handleBack() {
    if (ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) ?: false) {
      hideKeyboard()
    } else {
      closeSearch()
    }
  }

  private fun closeSearch() {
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
    val cancelledBeforeDraw = null != preparingReveal
    stopAnimation()
    searchOpen = open
    page?.searchOpen = open
    clearButton.visibility = View.INVISIBLE
    query.isEnabled = false
    if (!open) {
      hideKeyboard()
    }
    searchLayer.visibility = View.VISIBLE
    if (open && !keepsNavigation) {
      searchLayer.bringToFront()
    }
    contents.let {
      it.visibility = VISIBLE
      it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    navigation.importantForAccessibility = if (keepsNavigation) {
      IMPORTANT_FOR_ACCESSIBILITY_AUTO
    } else {
      IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    if (open) {
      page?.onSearchMode?.invoke(true)
    }
    val motion = animated && isAttachedToWindow &&
      (Build.VERSION_CODES.O > Build.VERSION.SDK_INT || ValueAnimator.areAnimatorsEnabled())
    updateNavigation(motion, revealing = true)
    if (!motion || !isHardwareAccelerated || cancelledBeforeDraw) {
      resetSearchColor()
      finishTransition(open)
      return
    }
    if (open) {
      // The hidden layer may never have drawn since the bar was attached. Record a clipped
      // frame before starting the hardware reveal, without flashing the complete search field.
      searchLayer.clipBounds = Rect()
      preparingReveal = searchLayer.doOnPreDraw {
        searchLayer.postOnAnimation(startPreparedReveal)
      }
      paintSearch(searchTint)
    } else {
      animateSearch(open = false)
    }
  }

  private fun animateSearch(open: Boolean) {
    if (!isAttachedToWindow || !isHardwareAccelerated || 0 >= searchLayer.width || 0 >= searchLayer.height ||
      0 >= trailing.width || 0 >= trailing.height
    ) {
      resetSearchColor()
      finishTransition(open)
      return
    }

    // CircularReveal expects coordinates in its own view, not in the window or toolbar.
    val bounds = searchButtonBounds()
    offsetRectIntoDescendantCoords(searchLayer, bounds)
    val width = searchLayer.width
    val height = searchLayer.height
    val x = (bounds.centerX() + (revealOffset?.x ?: 0)).coerceIn(0, width)
    val y = (bounds.centerY() + (revealOffset?.y ?: 0)).coerceIn(0, height)
    val radius = hypot(max(x, width - x).toDouble(), max(y, height - y).toDouble()).toFloat() + 1f
    val animator = ViewAnimationUtils.createCircularReveal(
      searchLayer, x, y, if (open) { 0f } else { radius }, if (open) { radius } else { 0f }
    )
    reveal = animator
    if (!open) {
      fadeSearchTo(searchTint)
    }
    animator.let {
      it.duration = if (open) { 300L } else { 240L }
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

  private fun finishTransition(focus: Boolean, notifyClose: Boolean = true) {
    navigation.let {
      it.isVisible = null != page?.navigation && (keepsNavigation || !searchOpen)
      it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }
    // Keep the underlying button measured for the reverse reveal, even after rotation.
    contents.let {
      it.visibility = if (searchOpen) { INVISIBLE } else { VISIBLE }
      it.importantForAccessibility = if (searchOpen) {
        IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      } else {
        IMPORTANT_FOR_ACCESSIBILITY_AUTO
      }
    }
    searchLayer.visibility = if (searchOpen) { View.VISIBLE } else { View.INVISIBLE }
    clearButton.visibility = if (searchOpen) { View.VISIBLE } else { View.INVISIBLE }
    query.isEnabled = searchOpen
    if (!searchOpen && notifyClose) {
      if (!query.text.isNullOrEmpty()) {
        query.text?.clear()
      }
      page?.onSearchMode?.invoke(false)
    } else if (focus) {
      focusSearch()
    }
  }

  private fun stopAnimation() {
    if (null != preparingReveal) {
      preparingReveal?.removeListener()
      preparingReveal = null
      searchLayer.removeCallbacks(startPreparedReveal)
      searchLayer.clipBounds = null
    }
    val old = reveal
    reveal = null
    old?.cancel()
    searchFade?.cancel()
    searchFade = null
  }

  private fun settleSearch() {
    val revealing = searchTransitionActive
    if (revealing || null != searchFade) {
      // A pause may keep the same page alive, including its Back callback and drawer lock.
      stopAnimation()
      resetSearchColor()
      if (revealing) {
        finishTransition(focus = false)
      }
    }
  }

  override fun onDetachedFromWindow() {
    settleSearch()
    popup?.dismiss()
    pendingKeyboard = false
    removeCallbacks(showKeyboard)
    super.onDetachedFromWindow()
  }
}
