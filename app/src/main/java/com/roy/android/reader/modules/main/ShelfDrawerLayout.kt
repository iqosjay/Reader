package com.roy.android.reader.modules.main

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.core.view.doOnLayout
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.LinearLayoutManager
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.theme.Palette
import java.util.EnumSet
import kotlin.math.abs

internal class ShelfDrawerLayout(context: Context, attrs: AttributeSet?, style: Int) : DrawerLayout(context, attrs, style) {
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, androidx.drawerlayout.R.attr.drawerLayoutStyle)
  constructor(context: Context) : this(context, null)

  enum class Lock { SEARCH, SELECTION, FAB, DRAG }

  val content = FrameLayout(context)
  private val panel = RecyclerListView(context).apply {
    this.id = R.id.shelf_drawer_list
    this.layoutManager = LinearLayoutManager(context)
    this.itemAnimator = null
    this.clipToPadding = false
    this.setPadding(0, 0, 0, 8.dpi)
  }
  private val locks = EnumSet.noneOf(Lock::class.java)
  private val back = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      dismiss(animated)
    }
  }
  private var navigate: ((Int) -> Unit)? = null
  private val listener = object : SimpleDrawerListener() {
    override fun onDrawerOpened(drawerView: View) {
      back.isEnabled = true
    }

    override fun onDrawerClosed(drawerView: View) {
      updateBack()
    }

    override fun onDrawerStateChanged(newState: Int) {
      updateBack(newState)
    }
  }
  private var stats = DrawerStats()
  private var animated = true
  private val slop = ViewConfiguration.get(context).scaledTouchSlop
  private var downX = 0f
  private var downY = 0f
  private var outside = false
  private var swiping = false

  init {
    id = R.id.shelf_drawer
    drawerElevation = 16.dpf
    setDrawerTitle(Gravity.START, resources.getString(R.string.app_name))
    addView(content, MATCH_PARENT, MATCH_PARENT)
    addView(panel, LayoutParams(320.dpi, MATCH_PARENT, Gravity.START))
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    panel.layoutParams.width = (MeasureSpec.getSize(widthMeasureSpec) - 64.dpi).coerceIn(1, 320.dpi)
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  fun bind(owner: LifecycleOwner, dispatcher: OnBackPressedDispatcher, selected: (Int) -> Unit) {
    navigate = selected
    dispatcher.addCallback(owner, back)
    addDrawerListener(listener)
    doOnLayout {
      // DrawerLayout persists lock modes, but a FAB expansion or drag ends on recreation.
      applyLock()
      updateBack()
    }
  }

  private fun updateBack(state: Int = STATE_IDLE) {
    back.isEnabled = STATE_IDLE != state || isDrawerVisible(panel)
  }

  fun paint(colors: Palette) {
    animated = !colors.eink && ReaderMotion.enabled(context)
    panel.setBackgroundColor(colors.surface)
    val adapter = panel.adapter as? ShelfDrawerAdapter
    if (null == adapter) {
      panel.adapter = ShelfDrawerAdapter(::select, colors).also { it.showStats(stats) }
    } else {
      adapter.paint(colors)
    }
  }

  fun showStats(value: DrawerStats) {
    stats = value
    (panel.adapter as? ShelfDrawerAdapter)?.showStats(value)
  }

  fun lock(reason: Lock, enabled: Boolean) {
    // Search and multi-selection can overlap. Releasing one must not unlock the other.
    val unlocked = locks.isEmpty()
    if (enabled) {
      locks.add(reason)
    } else {
      locks.remove(reason)
    }
    if (unlocked != locks.isEmpty()) {
      applyLock()
    }
  }

  private fun applyLock() {
    val mode = if (locks.isEmpty()) { LOCK_MODE_UNLOCKED } else { LOCK_MODE_LOCKED_CLOSED }
    if (mode != getDrawerLockMode(panel)) {
      setDrawerLockMode(mode, panel)
    }
  }

  fun openMenu() {
    if (locks.isEmpty()) {
      openDrawer(panel, animated)
    }
  }

  private fun select(destination: Int) {
    if (isAttachedToWindow && isDrawerOpen(panel) && locks.isEmpty()) {
      navigate?.invoke(destination)
    }
  }

  fun dismiss(animate: Boolean = false) {
    closeDrawer(panel, animate)
    updateBack()
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (animated) {
      return super.onInterceptTouchEvent(event)
    }
    // Preserve edge swipes without repainting every intermediate frame on e-ink.
    if (locks.isNotEmpty()) {
      return false
    }
    val visible = isDrawerVisible(panel)
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        swiping = false
        downX = event.x
        downY = event.y
        outside = downX < panel.left || downX >= panel.right
      }
      MotionEvent.ACTION_MOVE -> {
        val rtl = LAYOUT_DIRECTION_RTL == layoutDirection
        val edge = if (rtl) { width - downX } else { downX }
        val delta = if (rtl) { downX - event.x } else { event.x - downX }
        val distance = if (visible) { -delta } else { delta }
        if ((visible || 24.dpf >= edge) && distance > slop && distance > abs(event.y - downY)) {
          swiping = true
        }
      }
    }
    return swiping || visible && outside
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (animated) {
      return super.onTouchEvent(event)
    }
    if (MotionEvent.ACTION_UP == event.actionMasked && locks.isEmpty()) {
      if (isDrawerVisible(panel) && (outside || swiping)) {
        if (outside) {
          performClick()
        }
        dismiss()
      } else if (swiping) {
        openMenu()
      }
    }
    return true
  }

  override fun closeDrawers() {
    if (animated) {
      super.closeDrawers()
    } else {
      dismiss()
    }
  }

  fun release() {
    back.remove()
    removeDrawerListener(listener)
    navigate = null
    panel.adapter = null
  }
}
