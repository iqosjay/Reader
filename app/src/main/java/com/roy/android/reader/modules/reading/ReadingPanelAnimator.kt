package com.roy.android.reader.modules.reading

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator

internal class ReadingPanelAnimator(private val views: ReadingSurface) {
  private val sheets = views.run {
    mapOf(
      topSheet to ReadingPanel.MENU,
      bottomSheet to ReadingPanel.MENU,
      brightnessPanel to ReadingPanel.BRIGHTNESS,
      settingsPanel to ReadingPanel.SETTINGS,
      speedPanel to ReadingPanel.SPEED,
      themePanel to ReadingPanel.THEME,
      spacingPanel to ReadingPanel.SPACING
    )
  }
  private var motion: ValueAnimator? = null
  private var current: ReadingPanel? = null

  fun render(next: ReadingPanel, chapter: Int, animate: Boolean) {
    val prior = current
    if (prior == next) {
      return
    }
    current = next
    cancel()
    val animated = animate && views.isLaidOut && null != prior
    if (ReadingPanel.CATALOG == prior) {
      views.catalogPanel.hide(animated)
    }
    val page = ReadingPanel.PAGE == next
    views.let { panel ->
      panel.reader.importantForAccessibility = if (page) {
        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
      } else {
        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      }
      panel.outside.isVisible = !page
    }
    val offsets = mutableMapOf<View, Pair<Float, Float>>()
    sheets.forEach { (view, panel) ->
      val entering = panel == next
      if (entering || view.isVisible) {
        val hidden = if (view === views.topSheet) { -view.height.toFloat() } else { view.height.toFloat() }
        val start = if (view.isVisible) { view.translationY } else { hidden }
        val end = if (entering) { 0f } else { hidden }
        view.let {
          it.visibility = View.VISIBLE
          it.translationY = start
          it.importantForAccessibility = if (entering) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
          } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
          }
        }
        offsets[view] = start to end
      }
    }

    fun finishTransition() {
      sheets.forEach { (view, panel) ->
        view.let {
          it.visibility = if (panel == next) { View.VISIBLE } else { View.INVISIBLE }
          it.translationY = 0f
        }
      }
      if (ReadingPanel.CATALOG == next) {
        views.catalogPanel.show(chapter, animated)
      }
    }

    if (!animated || offsets.isEmpty()) {
      finishTransition()
      return
    }
    val animator = ValueAnimator.ofFloat(0f, 1f)
    motion = animator
    animator.run {
      duration = when {
        page || ReadingPanel.CATALOG == next -> 150L
        ReadingPanel.PAGE == prior           -> 180L
        else                                 -> 200L
      }
      interpolator = FastOutSlowInInterpolator()
      addUpdateListener { frame ->
        val fraction = frame.animatedFraction
        offsets.forEach { (view, ends) ->
          view.translationY = ends.first + fraction * (ends.second - ends.first)
          // Translation alone reuses the previous display list, including its old paper crop.
          (view.background as? PanelPaperDrawable)?.invalidateSelf()
        }
      }
      addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (motion === animation) {
            motion = null
            finishTransition()
          }
        }
      })
      start()
    }
  }

  private fun cancel() {
    // Clear ownership first so a cancelled exit cannot open the catalog over a new panel.
    val previous = motion
    motion = null
    previous?.cancel()
  }

  fun release() {
    cancel()
    views.catalogPanel.release()
  }
}
