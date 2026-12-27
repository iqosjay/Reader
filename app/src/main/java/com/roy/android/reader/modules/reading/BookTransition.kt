package com.roy.android.reader.modules.reading

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.roy.android.reader.base.BaseActivity

internal class BookTransition(private val page: BaseActivity<*, *>) : DefaultLifecycleObserver {
  private val host = page.host

  private enum class Motion { OPENING, CLOSING, RETURNING }

  private val container by lazy { host.window.findViewById<ViewGroup>(android.R.id.content) }
  private var layer: BookOpeningView? = null
  private var motion = Motion.OPENING
  private var preDraw: OneShotPreDrawListener? = null
  private var animator: ValueAnimator? = null
  private var finished: (() -> Unit)? = null
  private val timeout = Runnable { cancel() }
  // The shelf already owns Back while the outgoing page is still folding onto its cover.
  private val closingBack = object : OnBackPressedCallback(true) {
    override fun handleOnBackPressed() {}
  }

  val active get() = null != layer
  val returning get() = active && Motion.RETURNING == motion

  fun play(frame: BookFrames.Frame, onEnd: () -> Unit = {}, prepare: (BookOpeningView) -> Boolean) {
    cancel()
    val closing = frame is BookFrames.Page
    motion = if (closing) { Motion.CLOSING } else { Motion.OPENING }
    val background = when (frame) {
      is BookFrames.Shelf -> frame.background
      is BookFrames.Page  -> frame.image
    }
    val overlay = BookOpeningView(host)
    // Keep the outgoing screen visible while the real reader paginates or the list restores its cover.
    overlay.background = BitmapDrawable(host.resources, background).apply {
      this.gravity = Gravity.FILL
      this.isFilterBitmap = true
    }
    finished = onEnd
    layer = overlay
    container.addView(overlay, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    if (closing) {
      page.onBackPressedDispatcher.addCallback(page, closingBack)
    }
    page.lifecycle.addObserver(this)
    overlay.postDelayed(timeout, if (closing) { 180L } else { 1500L })

    fun beforeDraw() {
      preDraw = overlay.doOnPreDraw {
        if (layer !== overlay || returning) {
          return@doOnPreDraw
        }
        preDraw = null
        if (page.isFinishing || !page.isResumed) {
          cancel()
          return@doOnPreDraw
        }
        val ready = prepare(overlay)
        if (layer !== overlay || returning) {
          return@doOnPreDraw
        }
        if (!ready) {
          beforeDraw()
          // A decoded placeholder can complete without invalidating the cover.
          if (closing) {
            overlay.postInvalidateOnAnimation()
          }
          return@doOnPreDraw
        }
        overlay.removeCallbacks(timeout)
        if (closing) {
          overlay.background = null
        }
        animate(overlay)
      }
    }
    beforeDraw()
  }

  fun reverseOpening(onClosed: () -> Unit): Boolean {
    val overlay = layer ?: return false
    if (Motion.CLOSING == motion) {
      return false
    }
    if (returning) {
      return true
    }
    // The animator time is linear. Reusing the eased expansion here would jump at the handoff.
    val fraction = animator?.animatedFraction ?: 0f
    motion = Motion.RETURNING
    finished = onClosed
    stopMotion(overlay)
    if (0f < fraction) {
      animate(overlay, fraction)
    } else {
      // Pagination may still be pending, so there is no page to animate yet.
      completeReturn(overlay)
    }
    return true
  }

  private fun animate(overlay: BookOpeningView, from: Float = 0f) {
    val closing = Motion.CLOSING == motion
    val reverse = returning
    overlay.render(from, closing)
    animator = ValueAnimator.ofFloat(0f, 1f).apply {
      this.duration = if (reverse) { OpeningMotion.returnDuration(from) } else { OpeningMotion.DURATION }
      this.interpolator = LinearInterpolator()
      this.addUpdateListener {
        val elapsed = it.animatedFraction
        overlay.render(if (reverse) { OpeningMotion.returnFraction(from, elapsed) } else { elapsed }, closing)
      }
      this.addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (this@BookTransition.animator === animation) {
            this@BookTransition.animator = null
            if (reverse) {
              completeReturn(overlay)
            } else {
              this@BookTransition.cancel()
            }
          }
        }
      })
    }
    animator?.start()
  }

  private fun completeReturn(overlay: BookOpeningView) {
    val end = finished ?: return
    finished = null
    // Keep the shelf over the live reader until the virtual page leaves the stack.
    overlay.showShelf()
    end()
  }

  override fun onPause(owner: LifecycleOwner) {
    val overlay = layer ?: return
    if (returning) {
      stopMotion(overlay)
      completeReturn(overlay)
    } else {
      cancel()
    }
  }

  override fun onStop(owner: LifecycleOwner) = cancel()

  private fun stopMotion(overlay: BookOpeningView) {
    preDraw?.removeListener()
    preDraw = null
    overlay.removeCallbacks(timeout)
    animator?.let {
      it.removeAllListeners()
      it.removeAllUpdateListeners()
      it.cancel()
    }
    animator = null
  }

  fun cancel() {
    val overlay = layer ?: return
    val end = if (returning) { null } else { finished }
    finished = null
    layer = null
    page.lifecycle.removeObserver(this)
    closingBack.remove()
    stopMotion(overlay)
    container.removeView(overlay)
    end?.invoke()
  }
}
