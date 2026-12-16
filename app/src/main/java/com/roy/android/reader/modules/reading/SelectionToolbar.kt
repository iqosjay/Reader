package com.roy.android.reader.modules.reading

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ReadingSelectionToolbarBinding
import kotlin.math.roundToInt

enum class SelectionAction { HIGHLIGHT, NOTE, BOOKMARK, COPY, SHARE }

class SelectionToolbar(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ReadingSelectionToolbarBinding.inflate(LayoutInflater.from(context), this, true)
  private val first = RectF()
  private val last = RectF()
  private val arrow = Path()
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val radius = 4f * resources.displayMetrics.density
  private val tip = (8f * resources.displayMetrics.density).roundToInt()
  private val ease = FastOutSlowInInterpolator()
  var onAction: (SelectionAction) -> Unit = {}

  init {
    setWillNotDraw(false)
    // Only the scrollable action row receives touches. The space around the arrow stays draggable.
    setPadding(0, tip, 0, tip)
    outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, tip, view.width, view.height - tip, radius)
      }
    }
    views.run {
      selectionHighlight.setClickAction { onAction(SelectionAction.HIGHLIGHT) }
      selectionNote.setClickAction { onAction(SelectionAction.NOTE) }
      selectionBookmark.setClickAction { onAction(SelectionAction.BOOKMARK) }
      selectionCopy.setClickAction { onAction(SelectionAction.COPY) }
      selectionShare.setClickAction { onAction(SelectionAction.SHARE) }
    }
  }

  fun show(first: RectF, last: RectF, eink: Boolean) {
    this.first.set(first)
    this.last.set(last)
    paint.color = if (eink) Color.BLACK else 0xf2212121.toInt()
    animate().cancel()
    views.root.scrollTo(0, 0)
    visibility = VISIBLE
    requestLayout()
    invalidate()
    alpha = if (eink) 1f else 0f
    if (!eink) {
      animate().alpha(1f).setDuration(120L).setInterpolator(ease).start()
    }
  }

  fun hide() {
    animate().cancel()
    visibility = GONE
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val limit = (MeasureSpec.getSize(widthMeasureSpec) - 2 * radius.roundToInt()).coerceAtLeast(0)
    val spec = if (MeasureSpec.AT_MOST == MeasureSpec.getMode(widthMeasureSpec)) {
      MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST)
    } else {
      widthMeasureSpec
    }
    super.onMeasure(spec, heightMeasureSpec)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    val viewport = parent as? View ?: return
    val anchor = (first.left + last.right) * .5f
    val space = (viewport.width - viewport.paddingLeft - viewport.paddingRight - width).coerceAtLeast(0)
    val margin = minOf(radius, space * .5f)
    x = viewport.paddingLeft + (anchor - viewport.paddingLeft - width * .5f).coerceIn(margin, space - margin)
    // A spread can end higher than it starts. Avoid the opposite handle in either column.
    val above = minOf(first.top, last.bottom) - tip - height
    val below = maxOf(first.top, last.bottom) + tip
    val start = viewport.paddingTop.toFloat()
    val limit = (viewport.height - viewport.paddingBottom - height).toFloat().coerceAtLeast(start)
    val placeAbove = start <= above
    val position = when {
      placeAbove     -> above
      below <= limit -> below
      else           -> (first.top + last.bottom - height) * .5f
    }
    y = position.coerceIn(start, limit)

    val inset = minOf(radius + tip, width * .5f)
    val center = (anchor - x).coerceIn(inset, width - inset)
    val edge = if (placeAbove) height - tip.toFloat() else tip.toFloat()
    arrow.run {
      rewind()
      moveTo(center - tip, edge)
      lineTo(center, if (placeAbove) height.toFloat() else 0f)
      lineTo(center + tip, edge)
      close()
    }
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    canvas.drawRoundRect(0f, tip.toFloat(), width.toFloat(), height - tip.toFloat(), radius, radius, paint)
    canvas.drawPath(arrow, paint)
  }

  override fun onDetachedFromWindow() {
    animate().cancel()
    super.onDetachedFromWindow()
  }
}
