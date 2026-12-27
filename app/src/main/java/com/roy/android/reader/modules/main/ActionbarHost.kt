package com.roy.android.reader.modules.main

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.widgets.Actionbar
import lib.roy.android.ktv.base.VirtualActivity
import lib.roy.android.ktv.navigation.PageTransitionListener

/** The bar belongs to the window. Its resting slot keeps each page's overlays above it. */
internal class ActionbarHost(private val stage: FrameLayout) : PageTransitionListener, DefaultLifecycleObserver {
  private val bar = Actionbar(stage.context).apply { this.id = R.id.bar }
  private var owner: LifecycleOwner? = null
  private var restoreShelfSlot: (() -> Unit)? = null

  // The floating layer must have exactly the same outline as the resting slot, including the status inset.
  private val transitionLayer = FrameLayout(stage.context).apply {
    this.isSaveFromParentEnabled = false
  }

  override fun onPrepare(from: VirtualActivity, to: VirtualActivity, forward: Boolean, vertical: Boolean) {
    val source = (from as? BaseActivity<*, *>)?.barSlot
    val next = to as? BaseActivity<*, *> ?: return
    val destination = next.barSlot ?: return
    if (null == source || 0 >= source.width || 0 >= source.height) {
      // When leaving full-screen reading, let the destination slide in with its own bar.
      mount(destination)
      bar.show(next.actionbar)
      return
    }

    if (forward && from is MainActivity && from.drawerOpen) {
      // The drawer and its scrim stay still. Preserve the exposed strip of the shelf bar
      // while the real bar enters as part of the destination, including its top inset.
      val image = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
      source.draw(Canvas(image))
      val background = source.background
      source.background = BitmapDrawable(source.resources, image)
      restoreShelfSlot = {
        source.outlineProvider = null
        source.background = background
      }
      mount(destination)
      source.outlineProvider = ViewOutlineProvider.BOUNDS
      bar.show(next.actionbar)
      return
    }

    // Map the source bar into the common stage, including display cutouts and system insets.
    val position = IntArray(2)
    val origin = IntArray(2)
    source.getLocationInWindow(position)
    stage.getLocationInWindow(origin)
    transitionLayer.run {
      setPadding(0, source.paddingTop, 0, 0)
      setBackgroundColor(next.host.appearance.value.brand)
      elevation = source.elevation
    }
    val params = FrameLayout.LayoutParams(source.width, source.height, Gravity.TOP or Gravity.LEFT).apply {
      this.leftMargin = position[0] - origin[0]
      this.topMargin = position[1] - origin[1]
    }
    stage.addView(transitionLayer, params)
    mount(transitionLayer)
    // Reattaching an ImageView may jump its drawable to the target state.
    // Set the starting geometry after reparenting, before the first visible frame.
    bar.prepare(next.actionbar, forward)
  }

  override fun onProgress(fraction: Float) {
    if (bar.parent === transitionLayer) {
      bar.progress(fraction)
    }
  }

  override fun onSettled(page: VirtualActivity) {
    clearPageState()
    val target = page as? BaseActivity<*, *>
    val slot = target?.barSlot
    if (null == target || null == slot) {
      release()
      return
    }
    mount(slot)
    bar.show(target.actionbar)
    owner = target.viewLifecycleOwner
    target.viewLifecycleOwner.lifecycle.addObserver(this)
  }

  private fun mount(parent: FrameLayout) {
    if (bar.parent === parent) {
      return
    }
    unmount()
    parent.outlineProvider = ViewOutlineProvider.BOUNDS
    parent.addView(bar, MATCH_PARENT, MATCH_PARENT)
  }

  private fun unmount() {
    val parent = bar.parent as? FrameLayout ?: return
    parent.removeView(bar)
    // A colored but inactive slot must not project a second shadow during navigation.
    parent.outlineProvider = null
    if (parent === transitionLayer) {
      stage.removeView(transitionLayer)
    }
  }

  override fun onResume(owner: LifecycleOwner) {
    bar.resumeInput()
  }

  override fun onPause(owner: LifecycleOwner) {
    bar.suspendInput()
  }

  private fun clearPageState() {
    restoreShelfSlot?.invoke()
    restoreShelfSlot = null
    owner?.lifecycle?.removeObserver(this)
    owner = null
  }

  private fun release() {
    bar.release()
    unmount()
  }

  override fun onDetached() {
    clearPageState()
    release()
  }
}
