package com.roy.android.reader.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Offsets here belong to the displayed text. Sheet maps them back to the original chapter.
internal class SelectionLayout(private val layout: Layout, private val top: Int, private val height: Int) {
  val first = RectF()
  val last = RectF()
  private val paint = Paint()
  private val path = Path()
  private val firstLine = layout.getLineForVertical(top)
  private val lastLine = layout.getLineForVertical(top + height - 1)
  private val lines = arrayOfNulls<RectF>(lastLine - firstLine + 1)
  private var from = -1
  private var to = -1

  // Layout line boxes include the paragraph gap and both sides of a chapter heading.
  private fun bounds(line: Int): RectF {
    val index = line - firstLine
    lines[index]?.let { return it }
    val start = layout.getLineStart(line)
    val end = layout.getLineVisibleEnd(line)
    val text = layout.text as? Spanned
    val scale = text?.getSpans(start, end, RelativeSizeSpan::class.java)?.firstOrNull()?.sizeChange ?: 1f
    val baseline = layout.getLineBaseline(line) - top
    val upper = max((layout.getLineTop(line) - top).toFloat(), baseline + layout.paint.ascent() * scale)
    val lower = min((layout.getLineBottom(line) - top).toFloat(), baseline + layout.paint.descent() * scale)
    val a = layout.getPrimaryHorizontal(start)
    val b = horizontal(line, end)
    return RectF(min(a, b), upper, max(a, b), lower).also { lines[index] = it }
  }

  private fun horizontal(line: Int, offset: Int): Float {
    // A soft wrap shares one offset between two lines. Its primary caret is on the next line.
    if (offset == layout.getLineEnd(line) && line + 1 < layout.lineCount) {
      return if (Layout.DIR_RIGHT_TO_LEFT == layout.getParagraphDirection(line)) {
        layout.getLineLeft(line)
      } else {
        layout.getLineRight(line)
      }
    }
    return layout.getPrimaryHorizontal(offset)
  }

  fun characterAt(x: Float, y: Float): Int? {
    if (0f > y || height <= y) {
      return null
    }
    val line = layout.getLineForVertical(top + y.toInt())
    if (!bounds(line).contains(x, y)) {
      return null
    }
    val start = layout.getLineStart(line)
    val end = layout.getLineVisibleEnd(line)
    val caret = layout.getOffsetForHorizontal(line, x).coerceIn(start, end)
    val rtl = Layout.DIR_RIGHT_TO_LEFT == layout.getParagraphDirection(line)
    // A press on either side of a glyph must select the same character.
    val previous = end == caret || ((x < horizontal(line, caret)) != rtl)
    val index = if (previous) { caret - 1 } else { caret }
    if (index < start || index >= end || layout.text[index].isWhitespace()) {
      return null
    }
    return index
  }

  fun caretAt(x: Float, y: Float): Int {
    val line = layout.getLineForVertical(top + y.toInt().coerceIn(0, height - 1))
    val end = layout.getLineVisibleEnd(line)
    val caret = min(end, layout.getOffsetForHorizontal(line, x))
    // Android excludes the shared wrap offset from horizontal hit testing.
    if (caret < end && abs(x - horizontal(line, end)) < abs(x - horizontal(line, caret))) {
      return end
    }
    return caret
  }

  fun prepare(start: Int, end: Int): Boolean {
    if (from == start && to == end) {
      return !path.isEmpty
    }
    from = start
    to = end
    path.rewind()
    if (start >= end) {
      return false
    }
    val firstSelected = max(firstLine, layout.getLineForOffset(start))
    val lastSelected = min(lastLine, layout.getLineForOffset(end - 1))
    for (line in firstSelected..lastSelected) {
      val lineStart = layout.getLineStart(line)
      val lineEnd = layout.getLineVisibleEnd(line)
      if (lineStart >= lineEnd || start >= lineEnd || end <= lineStart) {
        continue
      }
      val row = bounds(line)
      if (start <= lineStart && lineEnd <= end) {
        last.set(row)
      } else {
        val a = horizontal(line, max(start, lineStart))
        val b = horizontal(line, min(end, lineEnd))
        last.set(min(a, b), row.top, max(a, b), row.bottom)
      }
      if (last.isEmpty) {
        continue
      }
      if (path.isEmpty) {
        first.set(last)
      }
      path.addRect(last, Path.Direction.CW)
    }
    return !path.isEmpty
  }

  fun draw(canvas: Canvas, color: Int) {
    paint.color = color
    canvas.drawPath(path, paint)
  }
}
