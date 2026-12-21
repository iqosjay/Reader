package com.roy.android.reader.modules.main

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.View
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

  // A moving bar is outside its page's inset clipping. Constrain the shadow to the
  // area below the status bar, leaving room underneath for the 4 dp projection.
  private val transitionLayer = FrameLayout(stage.context).apply {
    this.clipChildren = true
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
      bar.draw(Canvas(image))
      val background = source.background
      source.background = BitmapDrawable(source.resources, image)
      restoreShelfSlot = { source.background = background }
      mount(destination)
      bar.show(next.actionbar)
      return
    }

    // Map the source bar into the common stage, including display cutouts and system insets.
    val position = IntArray(2)
    val origin = IntArray(2)
    source.getLocationInWindow(position)
    stage.getLocationInWindow(origin)
    val params = FrameLayout.LayoutParams(source.width, MATCH_PARENT, Gravity.TOP or Gravity.LEFT).apply {
      this.leftMargin = position[0] - origin[0]
      this.topMargin = position[1] - origin[1]
    }
    stage.addView(transitionLayer, params)
    mount(transitionLayer, FrameLayout.LayoutParams(MATCH_PARENT, source.height))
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

  private fun mount(parent: FrameLayout, params: FrameLayout.LayoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) {
    if (bar.parent === parent) {
      return
    }
    unmount()
    // A transparent slot has no default outline. Give exactly one surface the shadow:
    // the elevated slot at rest, or the shared bar itself while it floats above both pages.
    if (parent === transitionLayer) {
      bar.outlineProvider = ViewOutlineProvider.BOUNDS
    } else {
      parent.outlineProvider = ViewOutlineProvider.BOUNDS
      bar.outlineProvider = null
    }
    parent.addView(bar, params)
  }

  private fun unmount() {
    val parent = bar.parent as? FrameLayout ?: return
    parent.removeView(bar)
    if (parent === transitionLayer) {
      stage.removeView(transitionLayer)
    } else {
      parent.outlineProvider = ViewOutlineProvider.BACKGROUND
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
