package com.roy.android.reader.modules.main

import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.core.graphics.Insets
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
    this.isEmptyViewEnabled = false
    this.clipToOutline = true
    this.outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) {
        val rtl = LAYOUT_DIRECTION_RTL == view.layoutDirection
        val left = if (rtl) { 0 } else { -16.dpi }
        val right = if (rtl) { view.width + 16.dpi } else { view.width }
        outline.setRoundRect(left, 0, right, view.height, 16.dpf)
      }
    }
    this.setPadding(0, 0, 0, 8.dpi)
  }
  private val locks = EnumSet.noneOf(Lock::class.java)
  private val back = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      dismiss(animated)
    }
  }
  var onSelect: ((Int) -> Unit)? = null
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
  private var tracking = false
  private var shift = 0f
  private var swiping = false

  init {
    id = R.id.shelf_drawer
    drawerElevation = 1.dpf
    setScrimColor(0x52000000)
    setDrawerTitle(Gravity.START, resources.getString(R.string.app_name))
    addView(content, MATCH_PARENT, MATCH_PARENT)
    addView(panel, LayoutParams(360.dpi, MATCH_PARENT, Gravity.START))
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    panel.layoutParams.width = (MeasureSpec.getSize(widthMeasureSpec) - 64.dpi).coerceIn(1, 360.dpi)
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  fun bind(owner: LifecycleOwner, dispatcher: OnBackPressedDispatcher) {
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

  fun applyInsets(edges: Insets) {
    content.setPadding(edges.left, edges.top, edges.right, edges.bottom)
    val start = if (LAYOUT_DIRECTION_RTL == layoutDirection) { edges.right } else { edges.left }
    panel.setPaddingRelative(start, edges.top, 0, edges.bottom + 8.dpi)
  }

  fun paint(colors: Palette) {
    animated = !colors.eink && ReaderMotion.enabled(context)
    // A translucent outline lets DrawerLayout draw the shelf behind the two end corners.
    val radius = 16.dpf
    panel.background = GradientDrawable().apply {
      this.setColor(colors.containerLow)
      this.cornerRadii = if (LAYOUT_DIRECTION_RTL == panel.layoutDirection) {
        floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
      } else {
        floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f)
      }
    }
    val adapter = panel.adapter as? ShelfDrawerAdapter
    if (null == adapter) {
      panel.adapter = ShelfDrawerAdapter(colors).also {
        it.onSelect = ::select
        it.showStats(stats)
      }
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
      onSelect?.invoke(destination)
    }
  }

  fun dismiss(animate: Boolean = false) {
    closeDrawer(panel, animate)
    updateBack()
  }

  private fun interceptSwipe(event: MotionEvent): Boolean {
    val rtl = LAYOUT_DIRECTION_RTL == layoutDirection
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        shift = 0f
        downX = event.x
        downY = event.y
        tracking = locks.isEmpty() && !isDrawerVisible(panel)
      }
      MotionEvent.ACTION_MOVE -> if (tracking) {
        val dx = if (rtl) { downX - event.x } else { event.x - downX }
        val gesture = HomeGesture.resolve(dx, event.y - downY, slop)
        if (HomeGesture.WAIT != gesture) {
          tracking = false
          if (HomeGesture.DRAWER == gesture && locks.isEmpty() && !isDrawerVisible(panel)) {
            return startDrag(event)
          }
        }
      }
      else                    -> tracking = false
    }
    return super.onInterceptTouchEvent(event)
  }

  // Start the native edge drag only after direction is known. The list sees real coordinates
  // and receives a normal CANCEL. DrawerLayout still owns velocity, settling and slide events.
  private fun startDrag(event: MotionEvent): Boolean {
    val edge = if (LAYOUT_DIRECTION_RTL == layoutDirection) { width - 1f } else { 1f }
    val down = MotionEvent.obtainNoHistory(event)
    try {
      down.action = MotionEvent.ACTION_DOWN
      down.setLocation(edge, downY)
      super.onInterceptTouchEvent(down)
    } finally {
      down.recycle()
    }
    shift = edge - downX
    val intercepted = translated(event) { super.onInterceptTouchEvent(event) }
    if (!intercepted) {
      shift = 0f
    }
    return intercepted
  }

  private inline fun translated(event: MotionEvent, handle: () -> Boolean): Boolean {
    val dx = shift
    if (0f == dx) {
      return handle()
    }
    event.offsetLocation(dx, 0f)
    return try {
      handle()
    } finally {
      event.offsetLocation(-dx, 0f)
    }
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (animated) {
      return interceptSwipe(event)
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
      val handled = translated(event) { super.onTouchEvent(event) }
      if (MotionEvent.ACTION_UP == event.actionMasked || MotionEvent.ACTION_CANCEL == event.actionMasked) {
        shift = 0f
      }
      return handled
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
    onSelect = null
    panel.adapter = null
  }
}
