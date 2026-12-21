package com.roy.android.reader.modules.main

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.ListContentView
import com.roy.android.reader.repo

internal class FloatingMenu(private val root: FrameLayout, private val shelf: ListContentView) {
  private val context = root.context
  private val menuScrim = View(context).apply {
    this.id = R.id.menu_scrim
    this.visibility = View.GONE
    this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    this.setBackgroundColor(0x99000000.toInt())
  }
  private val menuActions = LinearLayout(context).apply {
    this.id = R.id.menu_actions
    this.clipChildren = false
    this.clipToPadding = false
    this.gravity = Gravity.BOTTOM or Gravity.END
    this.orientation = LinearLayout.VERTICAL
    this.visibility = View.INVISIBLE
    this.setPaddingRelative(0, 0, 12.dpi, 84.dpi)
  }
  val iconDevice = icon(R.id.icon_device, R.drawable.ic_device)
  val iconNetwork = icon(R.id.icon_network, R.drawable.ic_network)
  val menuDevice = button(R.id.menu_device, iconDevice, R.string.import_device)
  val menuNetwork = button(R.id.menu_network, iconNetwork, R.string.import_network)
  val menuFab = FloatingActionButton(context).apply {
    this.id = R.id.menu_fab
    this.contentDescription = context.getString(R.string.open_menu)
    this.customSize = 56.dpi
    this.setRippleColor(context.getColorStateList(R.color.fab_ripple))
    this.setImageResource(R.drawable.ic_add)
  }
  private val buttons = listOf(menuDevice, menuNetwork)
  private val interpolator = FastOutSlowInInterpolator()
  private val closeOnBack = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() = collapse()
  }
  private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
    if (expanded && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
      stopTransition()
      applyPositions(true)
      menuFab.rotation = EXPANDED_ROTATION
      menuScrim.alpha = 1f
    }
  }
  var onExpandedChanged: (Boolean) -> Unit = {}
  private var expanded = false
  private var transition: AnimatorSet? = null
  private var taskRunning = false
  private var hiddenByScroll = false
  private var fabMotion: Animator? = null
  private val fabListener = object : AnimatorListenerAdapter() {
    override fun onAnimationStart(animation: Animator) {
      fabMotion = animation
    }

    override fun onAnimationEnd(animation: Animator) {
      if (animation === fabMotion) {
        fabMotion = null
      }
    }
  }
  private val scrollListener = object : RecyclerView.OnScrollListener() {
    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
      if (taskRunning || expanded) {
        return
      }
      // Reordering books can auto-scroll the list without a finger scrolling the shelf.
      val dragging = RecyclerView.SCROLL_STATE_DRAGGING == recyclerView.scrollState
      val hide = when {
        !recyclerView.canScrollVertically(-1) -> false
        0 == dy || !dragging                  -> return
        else                                  -> 0 < dy
      }
      if (hide != hiddenByScroll) {
        hiddenByScroll = hide
        updateFab()
      }
    }
  }

  init {
    menuActions.run {
      addView(menuDevice, WRAP_CONTENT, WRAP_CONTENT)
      addView(menuNetwork, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        this.topMargin = 12.dpi
      })
    }
    root.run {
      addView(menuScrim, MATCH_PARENT, MATCH_PARENT)
      addView(menuActions, MATCH_PARENT, MATCH_PARENT)
      addView(menuFab, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
        this.marginEnd = 16.dpi
        this.bottomMargin = 16.dpi
      })
    }
  }

  private fun icon(viewId: Int, image: Int) = ImageView(context, null, 0, R.style.Widget_Reader_FanActionIcon).apply {
    this.id = viewId
    this.setImageResource(image)
  }

  private fun button(viewId: Int, icon: ImageView, label: Int) = LinearLayout(context, null, 0, R.style.Widget_Reader_FanAction).apply {
    this.id = viewId
    this.contentDescription = context.getString(label)
    this.addView(icon, 48.dpi, 48.dpi)
    val caption = TextView(context, null, 0, R.style.Widget_Reader_FanActionLabel).apply {
      this.setText(label)
    }
    this.addView(caption, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
      this.topMargin = 4.dpi
    })
  }

  fun bind(owner: LifecycleOwner, back: OnBackPressedDispatcher) {
    back.addCallback(owner, closeOnBack)
    root.addOnLayoutChangeListener(layoutListener)
    shelf.list.addOnScrollListener(scrollListener)
    menuFab.run {
      addOnShowAnimationListener(fabListener)
      addOnHideAnimationListener(fabListener)
      setClickAction(1L) { setMenuExpanded(!expanded) }
    }
    menuScrim.setClickAction { collapse() }
  }

  fun action(button: View, execute: () -> Unit) {
    button.let { control ->
      control.accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
          super.onInitializeAccessibilityNodeInfo(host, info)
          info.className = Button::class.java.name
        }
      }
      control.setClickAction {
        if (expanded && control.isEnabled) {
          collapse()
          execute()
        }
      }
    }
  }

  fun collapse() = setMenuExpanded(false)

  fun setBusy(busy: Boolean) {
    if (taskRunning == busy) {
      return
    }
    taskRunning = busy
    hiddenByScroll = false
    if (busy) {
      collapse()
    }
    updateFab()
  }

  private fun updateFab() {
    if (taskRunning || hiddenByScroll) {
      menuFab.hide()
    } else {
      menuFab.show()
    }
    // Let Material restore its icon matrix and scale even when motion is disabled.
    if (taskRunning || context.repo.options.value.flag(PreferenceKeys.E_INK)) {
      fabMotion?.end()
    }
  }

  fun release() {
    onExpandedChanged = {}
    root.removeOnLayoutChangeListener(layoutListener)
    shelf.list.removeOnScrollListener(scrollListener)
    menuFab.run {
      removeOnShowAnimationListener(fabListener)
      removeOnHideAnimationListener(fabListener)
    }
    fabMotion?.cancel()
    stopTransition()
  }

  private fun stopTransition() {
    val previous = transition
    transition = null
    previous?.cancel()
  }

  private fun setMenuExpanded(open: Boolean) {
    if (expanded == open || (open && (taskRunning || hiddenByScroll))) {
      return
    }
    expanded = open
    onExpandedChanged(open)
    closeOnBack.isEnabled = open
    stopTransition()
    val menuDescription = if (open) {
      R.string.close_menu
    } else {
      R.string.open_menu
    }
    menuFab.contentDescription = context.getString(menuDescription)
    menuActions.apply {
      if (open && View.VISIBLE != this.visibility) {
        applyPositions(false)
        menuScrim.apply {
          this.alpha = 0f
          this.visibility = View.VISIBLE
        }
        this.visibility = View.VISIBLE
        this@FloatingMenu.shelf.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      }
      this.importantForAccessibility = if (open) {
        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
      } else {
        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      }
      this.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }
    val rotation = if (open) { EXPANDED_ROTATION } else { 0f }
    val alpha = if (open) { 1f } else { 0f }
    val animations = mutableListOf<Animator>(
      ObjectAnimator.ofFloat(menuFab, View.ROTATION, rotation),
      ObjectAnimator.ofFloat(menuScrim, View.ALPHA, alpha)
    )
    for (button in buttons) {
      val translationY = if (open) { 0f } else { collapsedTranslationY(button) }
      val scales = if (open) {
        floatArrayOf(button.scaleX, EXPANDED_SCALE_PEAK, 1f)
      } else {
        floatArrayOf(COLLAPSED_SCALE)
      }
      animations += ObjectAnimator.ofPropertyValuesHolder(
        button,
        PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, translationY),
        PropertyValuesHolder.ofFloat(View.ALPHA, alpha),
        PropertyValuesHolder.ofFloat(View.SCALE_X, *scales),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, *scales)
      )
    }
    transition = AnimatorSet().apply {
      this.playTogether(animations)
      this.duration = if (context.repo.options.value.flag(PreferenceKeys.E_INK)) { 0L } else { 240L }
      this.interpolator = this@FloatingMenu.interpolator
      this.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (animation === transition) {
            transition = null
            if (!open) {
              menuActions.visibility = View.INVISIBLE
              menuScrim.visibility = View.GONE
              shelf.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            }
          }
        }
      })
    }
    transition?.start()
  }

  private fun collapsedTranslationY(button: View): Float =
    menuFab.top + menuFab.height / 2f - menuActions.top - button.top - button.height / 2f

  private fun applyPositions(open: Boolean) {
    val alpha = if (open) { 1f } else { 0f }
    val scale = if (open) { 1f } else { COLLAPSED_SCALE }
    val fabCenterX = menuFab.left + menuFab.width / 2f
    for (button in buttons) {
      button.apply {
        this.translationX = fabCenterX - menuActions.left - this.left - this.width / 2f
        this.translationY = if (open) { 0f } else { collapsedTranslationY(this) }
        this.alpha = alpha
        this.scaleX = scale
        this.scaleY = scale
      }
    }
  }

  private companion object {
    const val COLLAPSED_SCALE = 0f
    const val EXPANDED_SCALE_PEAK = 1.2f
    const val EXPANDED_ROTATION = 135f
  }
}
