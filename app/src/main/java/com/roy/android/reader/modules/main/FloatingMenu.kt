package com.roy.android.reader.modules.main

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ActivityMainBinding
import com.roy.android.reader.R
import com.roy.android.reader.repo

internal class FloatingMenu(private val binding: ActivityMainBinding, owner: LifecycleOwner, back: OnBackPressedDispatcher) {
  private val buttons = binding.run { listOf(menuDevice, menuNetwork) }
  private val interpolator = FastOutSlowInInterpolator()
  private val closeOnBack = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() = collapse()
  }
  private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
    if (expanded && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
      stopTransition()
      applyPositions(true)
      binding.let { views ->
        views.menuFab.rotation = EXPANDED_ROTATION
        views.menuScrim.alpha = 1f
      }
    }
  }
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
    back.addCallback(owner, closeOnBack)
    binding.let { views ->
      views.root.addOnLayoutChangeListener(layoutListener)
      views.shelf.list.addOnScrollListener(scrollListener)
      views.menuFab.let {
        it.addOnShowAnimationListener(fabListener)
        it.addOnHideAnimationListener(fabListener)
        it.setClickAction(1L) { setExpanded(!expanded) }
      }
      views.menuScrim.setClickAction { collapse() }
    }
  }

  fun action(button: View, execute: () -> Unit) {
    button.accessibilityDelegate = object : View.AccessibilityDelegate() {
      override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = Button::class.java.name
      }
    }
    button.setClickAction {
      if (expanded && button.isEnabled) {
        collapse()
        execute()
      }
    }
  }

  fun collapse() = setExpanded(false)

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
      binding.menuFab.hide()
    } else {
      binding.menuFab.show()
    }
    // Let Material restore its icon matrix and scale even when motion is disabled.
    if (taskRunning || binding.root.context.repo.options.value.flag("eink")) {
      fabMotion?.end()
    }
  }

  fun release() {
    binding.run {
      root.removeOnLayoutChangeListener(layoutListener)
      shelf.list.removeOnScrollListener(scrollListener)
      menuFab.run {
        removeOnShowAnimationListener(fabListener)
        removeOnHideAnimationListener(fabListener)
      }
    }
    fabMotion?.cancel()
    stopTransition()
  }

  private fun stopTransition() {
    val previous = transition
    transition = null
    previous?.cancel()
  }

  private fun setExpanded(open: Boolean) {
    if (expanded == open || (open && (taskRunning || hiddenByScroll))) {
      return
    }
    expanded = open
    closeOnBack.isEnabled = open
    stopTransition()
    val menuDescription = if (open) {
      R.string.close_menu
    } else {
      R.string.open_menu
    }
    binding.let { views ->
      views.menuFab.contentDescription = views.root.context.getString(menuDescription)
      views.menuActions.apply {
        if (open && View.VISIBLE != this.visibility) {
          applyPositions(false)
          views.menuScrim.apply {
            this.alpha = 0f
            this.visibility = View.VISIBLE
          }
          this.visibility = View.VISIBLE
          views.shelf.root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        this.importantForAccessibility = if (open) {
          View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
          View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
      }
    }
    val rotation = if (open) EXPANDED_ROTATION else 0f
    val alpha = if (open) 1f else 0f
    val animations = binding.let { views ->
      mutableListOf<Animator>(
        ObjectAnimator.ofFloat(views.menuFab, View.ROTATION, rotation),
        ObjectAnimator.ofFloat(views.menuScrim, View.ALPHA, alpha)
      )
    }
    for (button in buttons) {
      val translationY = if (open) 0f else collapsedTranslationY(button)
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
      playTogether(animations)
      this.duration = if (binding.root.context.repo.options.value.flag("eink")) 0L else 240L
      this.interpolator = this@FloatingMenu.interpolator
      addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (animation === transition) {
            transition = null
            if (!open) {
              binding.let {
                it.menuActions.visibility = View.INVISIBLE
                it.menuScrim.visibility = View.GONE
                it.shelf.root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
              }
            }
          }
        }
      })
    }
    transition?.start()
  }

  private fun collapsedTranslationY(button: View): Float = binding.run {
    menuFab.top + menuFab.height / 2f - menuActions.top - button.top - button.height / 2f
  }

  private fun applyPositions(open: Boolean) = binding.run {
    val alpha = if (open) 1f else 0f
    val scale = if (open) 1f else COLLAPSED_SCALE
    val fabCenterX = menuFab.left + menuFab.width / 2f
    for (button in buttons) {
      button.apply {
        this.translationX = fabCenterX - menuActions.left - this.left - this.width / 2f
        this.translationY = if (open) 0f else collapsedTranslationY(this)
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
