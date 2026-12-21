package com.roy.android.reader.reader

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.roy.android.reader.common.util.Dimensions.dpf
import kotlin.math.max
import kotlin.math.min

internal class SelectionPage(val sheet: Sheet, val left: Float, val top: Float, val visible: RectF) {
  fun distance(x: Float, y: Float): Float {
    val dx = x - x.coerceIn(visible.left, visible.right)
    val dy = y - y.coerceIn(visible.top, visible.bottom)
    return dx * dx + dy * dy
  }
}

// The viewport stays fixed for a selection. Reflow, navigation and auto-reading discard it.
internal class TextSelection private constructor(
  private val pages: List<SelectionPage>,
  private val anchor: Selection,
  style: ReadingStyle
) {
  private enum class Handle { INITIAL, START, END }

  private val handleColor = when {
    style.eink                            -> Color.BLACK
    1.5 > contrastWithPaper(style.paper)  -> style.ink
    else                                  -> ORANGE
  }
  val tint = ColorUtils.setAlphaComponent(handleColor, if (style.eink) { 64 } else { 76 })
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val radius = 4.dpf
  private val stroke = 2.dpf
  private val highlightStroke = 1.dpf
  private val lensMargin = 8.dpf
  private val lensGap = 52.dpf
  private val lensWidth = 128.dpf
  private val lensHeight = 64.dpf
  private val lens = RectF()
  private val clip = Path()
  private val line = RectF()
  private val tail = RectF()
  private var handle: Handle? = Handle.INITIAL
  private var dx = 0f
  private var dy = 0f
  private var focusX = 0f
  private var focusY = 0f
  val first = RectF()
  val last = RectF()
  var value = anchor
    private set

  private fun update(range: Selection): Boolean {
    var found = false
    for (page in pages) {
      if (!page.sheet.selectionBounds(range, line, tail)) {
        continue
      }
      line.offset(page.left, page.top)
      tail.offset(page.left, page.top)
      if (!line.intersect(page.visible) || !tail.intersect(page.visible)) {
        continue
      }
      if (!found) {
        first.set(line)
        found = true
      }
      last.set(tail)
    }
    if (found) {
      value = range
    }
    return found
  }

  fun grab(x: Float, y: Float): Boolean {
    fun distance(a: Float, b: Float) = (x - a) * (x - a) + (y - b) * (y - b)
    val start = distance(first.left, first.top - radius)
    val end = distance(last.right, last.bottom + radius)
    val target = 24.dpf
    if (min(start, end) > target * target) {
      return false
    }
    if (start < end) {
      handle = Handle.START
      focusX = first.left
      focusY = first.centerY()
    } else {
      handle = Handle.END
      focusX = last.right
      focusY = last.centerY()
    }
    // Keep the point under the handle stable even if the finger lands off-center.
    dx = focusX - x
    dy = focusY - y
    return true
  }

  fun move(x: Float, y: Float) {
    val active = handle ?: return
    val px = x + dx
    val py = y + dy
    val page = pages.minBy { it.distance(px, py) }
    focusX = px.coerceIn(page.visible.left, page.visible.right)
    focusY = py.coerceIn(page.visible.top, max(page.visible.top, page.visible.bottom - 1f))
    val localX = focusX - page.left
    val localY = focusY - page.top
    val sheet = page.sheet
    var from = value.start.offset
    var to = value.end
    when (active) {
      Handle.INITIAL -> {
        val glyph = sheet.characterAt(localX, localY)
        val caret = glyph?.first ?: sheet.selectionEndAt(localX, localY, true)
        from = min(anchor.start.offset, caret)
        to = max(anchor.end, glyph?.let { it.last + 1 } ?: caret)
      }
      Handle.START   -> from = sheet.selectionEndAt(localX, localY, true)
      Handle.END     -> to = sheet.selectionEndAt(localX, localY, false)
    }
    if (from >= to || (value.start.offset == from && value.end == to)) {
      return
    }
    val text = sheet.source.text.substring(from, to)
    if (text.isNotBlank()) {
      update(Selection(anchor.start.copy(offset = from), to, text))
    }
  }

  fun release() {
    handle = null
  }

  fun draw(canvas: Canvas, viewport: Rect, drawText: (Canvas) -> Unit) {
    paint.let {
      it.style = Paint.Style.FILL
      it.color = handleColor
      it.strokeWidth = stroke
    }
    canvas.let {
      it.drawLine(first.left, first.top, first.left, first.bottom, paint)
      it.drawLine(last.right, last.top, last.right, last.bottom, paint)
      it.drawCircle(first.left, first.top - radius, radius, paint)
      it.drawCircle(last.right, last.bottom + radius, radius, paint)
    }
    if (null == handle) {
      return
    }

    // Redraw the laid-out page into a clipped lens. No screenshots or bitmap copies per motion event.
    val w = min(lensWidth, viewport.width() - 2 * lensMargin)
    val h = min(lensHeight, viewport.height() * .3f)
    if (0f >= w || 0f >= h) {
      return
    }
    val start = viewport.left + lensMargin
    val left = (focusX - w / 2).coerceIn(start, max(start, viewport.right - w - lensMargin))
    val above = focusY - lensGap - h
    val below = min(viewport.bottom - lensMargin - h, focusY + lensGap)
    val top = if (viewport.top + lensMargin <= above) { above } else { below.coerceAtLeast(viewport.top.toFloat()) }
    lens.set(left, top, left + w, top + h)
    clip.let {
      it.rewind()
      it.addRoundRect(lens, radius, radius, Path.Direction.CW)
    }
    canvas.let {
      it.save()
      it.clipPath(clip)
      it.translate(lens.centerX(), lens.centerY())
      it.scale(1.35f, 1.35f)
      it.translate(-focusX, -focusY)
      drawText(it)
      it.restore()
    }
    paint.let {
      it.style = Paint.Style.STROKE
      it.color = 0x99000000.toInt()
      it.strokeWidth = stroke
    }
    canvas.drawPath(clip, paint)
    paint.let {
      it.color = 0xccffffff.toInt()
      it.strokeWidth = highlightStroke
    }
    canvas.drawPath(clip, paint)
  }

  companion object {
    private val ORANGE = 0xffff7900.toInt()

    private fun contrastWithPaper(paper: Int) = ColorUtils.calculateContrast(ORANGE, ColorUtils.setAlphaComponent(paper, 255))

    fun begin(pages: List<SelectionPage>, x: Float, y: Float, style: ReadingStyle): TextSelection? {
      val page = pages.firstOrNull { it.visible.contains(x, y) } ?: return null
      val range = page.sheet.characterAt(x - page.left, y - page.top) ?: return null
      val start = page.sheet.start.copy(offset = range.first)
      val anchor = Selection(start, range.last + 1, page.sheet.source.text.substring(range))
      // Marks store a chapter and two source offsets. Allow adjacent visible sheets of that chapter.
      val chapter = pages.filter { it.sheet.start.chapter == start.chapter }
      val state = TextSelection(chapter, anchor, style)
      if (!state.update(anchor)) {
        return null
      }
      return state.apply {
        this.focusX = first.centerX()
        this.focusY = first.centerY()
      }
    }
  }
}
