package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.core.view.children
import androidx.drawerlayout.widget.DrawerLayout
import kotlin.math.abs
import kotlin.math.roundToInt

class CatalogDrawerLayout(context: Context, attrs: AttributeSet?, style: Int) : DrawerLayout(context, attrs, style) {
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, androidx.drawerlayout.R.attr.drawerLayoutStyle)
  constructor(context: Context) : this(context, null)

  private val panel by lazy { children.filterIsInstance<CatalogPanel>().single() }
  private val margin = (56 * resources.displayMetrics.density).roundToInt()
  private val maxWidth by lazy { panel.layoutParams.width }
  private val slop = ViewConfiguration.get(context).scaledTouchSlop
  private var downX = 0f
  private var downY = 0f
  private var outside = false
  internal var eink = false

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    // The parent has already excluded the system bars, cutouts and keyboard.
    panel.layoutParams.width = (MeasureSpec.getSize(widthMeasureSpec) - margin).coerceIn(1, maxWidth)
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (LOCK_MODE_LOCKED_CLOSED == getDrawerLockMode(panel)) {
      return isDrawerVisible(panel)
    }
    if (MotionEvent.ACTION_DOWN == event.actionMasked) {
      downX = event.x
      downY = event.y
      outside = downX < panel.left || downX >= panel.right
    }
    val dx = event.x - downX
    if (!outside && MotionEvent.ACTION_MOVE == event.actionMasked && panel.canPage(downY - panel.top, dx)) {
      // Let the pager change tabs before allowing a swipe past the last tab to close the drawer.
      return false
    }
    if (!eink) {
      return super.onInterceptTouchEvent(event)
    }
    // E-ink readers should not repaint the drawer on every frame of a drag or a fling.
    val distance = if (LAYOUT_DIRECTION_RTL == layoutDirection) dx else -dx
    return outside || (distance > slop && distance > abs(event.y - downY))
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!eink) {
      return super.onTouchEvent(event)
    }
    if (MotionEvent.ACTION_UP == event.actionMasked && isDrawerVisible(panel)) {
      if (outside) {
        performClick()
      }
      closeDrawers()
    }
    return true
  }

  override fun closeDrawers() {
    if (eink) {
      closeDrawer(panel, false)
    } else {
      super.closeDrawers()
    }
  }
}
