package com.roy.android.reader.modules.reading.catalog

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt

internal class CatalogScroller(
  private val list: RecyclerView,
  private val handle: View,
  private val manager: LinearLayoutManager
) : RecyclerView.OnScrollListener(), View.OnTouchListener {
  private val slop = ViewConfiguration.get(handle.context).scaledTouchSlop
  private var dragging = false
  private var down = 0f
  private var origin = 0f
  private val travel get() = (list.height - handle.height).coerceAtLeast(0)
  private val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> sync() }

  init {
    list.let {
      it.addOnScrollListener(this)
      it.addOnLayoutChangeListener(layout)
    }
    handle.let {
      it.addOnLayoutChangeListener(layout)
      it.setOnTouchListener(this)
    }
  }

  override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = sync()

  private fun sync() {
    if (dragging) {
      return
    }
    val distance = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()
    handle.visibility = if (0 < distance && 0 < travel) { View.VISIBLE } else { View.INVISIBLE }
    if (0 < distance) {
      handle.translationY = travel * (list.computeVerticalScrollOffset().toFloat() / distance).coerceIn(0f, 1f)
    }
  }

  override fun onTouch(view: View, event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN   -> {
        list.stopScroll()
        view.parent.requestDisallowInterceptTouchEvent(true)
        down = event.rawY
        origin = view.translationY
      }
      MotionEvent.ACTION_MOVE   -> {
        // Local coordinates move with the handle, so use screen coordinates for the drag delta.
        val delta = event.rawY - down
        if (dragging || abs(delta) >= slop) {
          dragging = true
          scrub(origin + delta)
        }
      }
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> {
        view.parent.requestDisallowInterceptTouchEvent(false)
        if (!dragging && MotionEvent.ACTION_UP == event.actionMasked) {
          view.performClick()
        }
        dragging = false
        sync()
      }
    }
    return true
  }

  private fun scrub(y: Float) {
    val count = manager.itemCount
    val range = list.computeVerticalScrollRange()
    if (0 == travel || 0 == count || 0 >= range) {
      return
    }
    val top = y.coerceIn(0f, travel.toFloat())
    handle.translationY = top
    val offset = (range - list.computeVerticalScrollExtent()).coerceAtLeast(0) * (top / travel)
    val rowHeight = range.toFloat() / count
    val index = (offset / rowHeight).toInt().coerceIn(0, count - 1)
    manager.scrollToPositionWithOffset(index, (index * rowHeight - offset).roundToInt())
  }

  fun release() {
    list.let {
      it.removeOnScrollListener(this)
      it.removeOnLayoutChangeListener(layout)
    }
    handle.let {
      it.removeOnLayoutChangeListener(layout)
      it.setOnTouchListener(null)
    }
  }
}
