package com.roy.android.reader.modules.main

import android.animation.ValueAnimator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.core.animation.doOnEnd
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.ListContentView
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt

internal class FloatingMenu(root: FrameLayout, private val shelf: ListContentView) {
  var onExpandedChanged: ((Boolean) -> Unit)? = null
  var onDevice: (() -> Unit)? = null
  var onNetwork: (() -> Unit)? = null

  private val context = root.context
  private val layer = FrameLayout(context).apply {
    this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  }
  private val scrim = View(context).apply {
    this.id = R.id.menu_scrim
    this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    this.setOnClickListener { collapse() }
    this.isFocusable = false
    this.isVisible = false
  }
  private val controls = FloatingMenuButtons(context)
  private val device = controls.action(R.drawable.ic_device, R.string.import_device) { onDevice?.let(::choose) }
  private val network = controls.action(R.drawable.ic_network, R.string.import_network) { onNetwork?.let(::choose) }
  private val actions = ScrollView(context).apply {
    this.id = R.id.menu_actions
    this.isVerticalScrollBarEnabled = false
    this.overScrollMode = View.OVER_SCROLL_NEVER
    this.isFocusable = false
    this.visibility = View.INVISIBLE
    this.addView(LinearLayout(context).apply {
      this.orientation = LinearLayout.VERTICAL
      this.gravity = Gravity.END
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      this.setOnClickListener { collapse() }
      this.isFocusable = false
      this.addView(device, WRAP_CONTENT, WRAP_CONTENT)
      this.addView(network, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { this.topMargin = 4.dpi })
    }, WRAP_CONTENT, WRAP_CONTENT)
  }

  private var animator: ValueAnimator? = null
  private var pose = FloatingMenuMotion()
  private var expanded = false
  private var buttonVisible = true
  private var eink = false
  private val buttonEasing = FastOutSlowInInterpolator()
  private val focusPolicy = shelf.descendantFocusability
  private val accessibility = shelf.importantForAccessibility
  private val closeOnBack = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() = collapse()
  }
  private val gestures = object : RecyclerView.SimpleOnItemTouchListener() {
    private val drag = FloatingButtonDrag(ViewConfiguration.get(context).scaledTouchSlop)
    private var startX = 0f
    private var startY = 0f

    override fun onInterceptTouchEvent(rv: RecyclerView, event: MotionEvent): Boolean {
      if (layer.isVisible && !scrim.isVisible && 1 == event.pointerCount) {
        when (event.actionMasked) {
          MotionEvent.ACTION_DOWN -> {
            startX = event.rawX
            startY = event.rawY
            drag.begin()
          }
          MotionEvent.ACTION_MOVE -> drag.move(event.rawX - startX, event.rawY - startY)?.let(::showButton)
          else                    -> drag.cancel()
        }
      } else {
        drag.cancel()
      }
      return false
    }
  }

  init {
    val edge = Gravity.BOTTOM or Gravity.END
    val size = 56.dpi
    val margin = 16.dpi
    device.id = R.id.menu_device
    network.id = R.id.menu_network
    controls.main.run {
      id = R.id.menu_fab
      setOnClickListener { toggle(!expanded) }
      contentDescription = context.getString(R.string.open_menu)
      addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> render(pose) }
    }
    shelf.list.updatePadding(bottom = size + 2 * margin)
    // The title bar and the list already share a page in Reader. One sibling covers both.
    layer.run {
      addView(scrim, MATCH_PARENT, MATCH_PARENT)
      addView(actions, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, edge).apply {
        this.marginEnd = margin
        this.marginStart = margin
        this.topMargin = 8.dpi
        this.bottomMargin = size + margin + 8.dpi
      })
      addView(controls.main, FrameLayout.LayoutParams(size, size, edge).apply {
        this.marginEnd = margin
        this.bottomMargin = margin
      })
    }
    paint(context.repo.options.value.palette(context))
    root.addView(layer, MATCH_PARENT, MATCH_PARENT)
  }

  fun bind(owner: LifecycleOwner, back: OnBackPressedDispatcher) {
    back.addCallback(owner, closeOnBack)
    shelf.list.addOnItemTouchListener(gestures)
  }

  fun paint(colors: Palette) {
    eink = colors.eink
    scrim.setBackgroundColor(colors.surface)
    controls.paint(colors, device, network)
    render(pose)
  }

  private fun choose(action: () -> Unit) {
    if (expanded) {
      reset()
      action()
    }
  }

  fun setAvailable(available: Boolean) {
    if (!available && layer.isVisible) {
      reset()
      restoreButton()
    }
    layer.isVisible = available
  }

  private fun showButton(visible: Boolean) {
    if (buttonVisible == visible) {
      return
    }
    buttonVisible = visible
    controls.main.run {
      animate().cancel()
      visibility = View.VISIBLE
      isClickable = visible
      isFocusable = visible
      val scale = if (visible) { 1f } else { 0f }
      if (eink || !ReaderMotion.enabled(context)) {
        alpha = scale
        scaleX = scale
        scaleY = scale
        if (!visible) {
          visibility = View.INVISIBLE
        }
        return
      }
      animate().alpha(scale).scaleX(scale).scaleY(scale)
        .setInterpolator(buttonEasing)
        .setDuration(if (visible) { 200L } else { 160L })
        .withEndAction {
          if (!buttonVisible) {
            visibility = View.INVISIBLE
          }
        }.start()
    }
  }

  private fun restoreButton() {
    buttonVisible = true
    controls.main.run {
      animate().cancel()
      visibility = View.VISIBLE
      isClickable = true
      isFocusable = true
      alpha = 1f
      scaleX = 1f
      scaleY = 1f
    }
  }

  private fun collapse() {
    if (expanded) {
      toggle(false)
    }
  }

  private fun toggle(open: Boolean) {
    if (!layer.isVisible || !buttonVisible) {
      return
    }
    stopMotion()
    restoreButton()
    expanded = open
    if (!scrim.isVisible) {
      shelf.list.stopScroll()
      shelf.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
      shelf.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      scrim.isVisible = true
      closeOnBack.isEnabled = true
      onExpandedChanged?.invoke(true)
      if (!layer.isInTouchMode) {
        controls.main.requestFocus()
      }
    }
    controls.main.contentDescription = context.getString(if (open) { R.string.close_menu } else { R.string.open_menu })
    actions.visibility = View.VISIBLE
    actions.importantForAccessibility = if (open) {
      View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    } else {
      View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    val start = pose
    if (eink || !ReaderMotion.enabled(context)) {
      if (open) {
        render(start.towards(true, 1f))
      } else {
        reset()
      }
      return
    }
    val motion = ValueAnimator.ofFloat(0f, 1f)
    animator = motion
    motion.run {
      duration = FloatingMenuMotion.duration(open)
      interpolator = LinearInterpolator()
      addUpdateListener { render(start.towards(open, it.animatedFraction)) }
      doOnEnd {
        if (animator === motion) {
          animator = null
          if (!open) {
            reset()
          }
        }
      }
      start()
    }
  }

  private fun render(frame: FloatingMenuMotion) {
    pose = frame
    scrim.alpha = if (eink) { frame.scrim } else { (242 * frame.scrim).roundToInt() / 255f }
    controls.morph(frame.button)
    controls.reveal(device, frame.device)
    controls.reveal(network, frame.network)
  }

  private fun stopMotion() {
    val previous = animator
    animator = null
    previous?.cancel()
  }

  fun reset() {
    if (!scrim.isVisible) {
      return
    }
    stopMotion()
    expanded = false
    closeOnBack.isEnabled = false
    render(FloatingMenuMotion())
    controls.main.contentDescription = context.getString(R.string.open_menu)
    actions.visibility = View.INVISIBLE
    actions.scrollTo(0, 0)
    scrim.isVisible = false
    shelf.descendantFocusability = focusPolicy
    shelf.importantForAccessibility = accessibility
    onExpandedChanged?.invoke(false)
    if (!layer.isInTouchMode) {
      controls.main.requestFocus()
    }
  }

  fun release() {
    onExpandedChanged = null
    reset()
    controls.main.animate().cancel()
    closeOnBack.remove()
    shelf.list.removeOnItemTouchListener(gestures)
  }
}
