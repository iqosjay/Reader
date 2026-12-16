package com.roy.android.reader.modules.reading

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

internal class BookTransition(private val host: AppCompatActivity) : DefaultLifecycleObserver {
  private val container by lazy { host.window.findViewById<ViewGroup>(android.R.id.content) }
  private var layer: BookOpeningView? = null
  private var animator: ValueAnimator? = null
  private var finished: (() -> Unit)? = null
  private val timeout = Runnable { cancel() }
  private val back = object : OnBackPressedCallback(true) {
    override fun handleOnBackPressed() = cancel()
  }

  val active get() = null != layer

  fun play(frame: BookFrames.Frame, onEnd: () -> Unit = {}, prepare: (BookOpeningView) -> Boolean) {
    cancel()
    val closing = frame is BookFrames.Page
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
      host.onBackPressedDispatcher.addCallback(host, back)
    }
    host.lifecycle.addObserver(this)
    overlay.postDelayed(timeout, if (closing) 180L else 1500L)

    fun beforeDraw() {
      overlay.doOnPreDraw {
        if (layer !== overlay) {
          return@doOnPreDraw
        }
        if (host.isFinishing || Lifecycle.State.RESUMED != host.lifecycle.currentState) {
          cancel()
          return@doOnPreDraw
        }
        if (!prepare(overlay)) {
          if (layer !== overlay) {
            return@doOnPreDraw
          }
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
        animate(overlay, closing)
      }
    }
    beforeDraw()
  }

  private fun animate(overlay: BookOpeningView, closing: Boolean) {
    overlay.render(0f, closing)
    animator = ValueAnimator.ofFloat(0f, 1f).apply {
      this.duration = OpeningMotion.DURATION
      this.interpolator = LinearInterpolator()
      addUpdateListener { overlay.render(it.animatedFraction, closing) }
      addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (this@BookTransition.animator === animation) {
            this@BookTransition.animator = null
            this@BookTransition.cancel()
          }
        }
      })
    }
    animator?.start()
  }

  override fun onPause(owner: LifecycleOwner) = cancel()
  override fun onStop(owner: LifecycleOwner) = cancel()

  fun cancel() {
    val overlay = layer ?: return
    layer = null
    host.lifecycle.removeObserver(this)
    back.remove()
    overlay.removeCallbacks(timeout)
    animator?.let {
      it.removeAllListeners()
      it.removeAllUpdateListeners()
      it.cancel()
    }
    animator = null
    container.removeView(overlay)
    val end = finished
    finished = null
    end?.invoke()
  }
}
