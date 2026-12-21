package com.roy.android.reader.reader

import com.roy.android.reader.parser.Position
import kotlin.math.ceil

enum class AutoMode { COVER, SCROLL }

internal data class PageLayout(val scrolling: Boolean, val columns: Int)

internal fun ReadingStyle.pageLayout(landscape: Boolean, automatic: AutoMode?): PageLayout {
  // A sweep over two columns would erase text in the right column before it can be read.
  val scrolling = when {
    eink              -> false
    null == automatic -> Mode.SCROLL == mode
    else              -> AutoMode.SCROLL == automatic
  }
  val dual = landscape && spread && !scrolling && (null == automatic || eink)
  return PageLayout(scrolling, if (dual) { 2 } else { 1 })
}

internal fun scrollLimit(contentHeight: Int, viewport: Int) = (contentHeight - viewport).coerceAtLeast(0)

// A bookmark or search hit may point inside a line. The first pixel of forward
// scrolling must not move that anchor backwards to the start of the line.
internal fun scrollAnchor(previous: Position, chapter: Int, firstOffset: Int, forward: Boolean): Position {
  if (previous.chapter == chapter && (previous.offset == firstOffset || forward && previous.offset > firstOffset)) {
    return previous
  }
  return Position(chapter, firstOffset)
}

/** A fraction of a page survives pauses and rate changes, independent of the frame rate. */
internal class PageClock {
  private var startedAt: Long? = null
  private var saved = 0.0
  private var duration = 1L

  fun setRunning(now: Long, running: Boolean, secondsPerPage: Int) {
    val millis = secondsPerPage.coerceAtLeast(1) * 1000L
    if (duration == millis && running == (null != startedAt)) {
      return
    }
    saved = fraction(now)
    duration = millis
    startedAt = if (running) { now } else { null }
  }

  fun fraction(now: Long): Double {
    val start = startedAt ?: return saved
    val elapsed = (now - start).coerceAtLeast(0L)
    return (saved + elapsed.toDouble() / duration).coerceAtMost(1.0)
  }

  fun remainingMillis(now: Long) = ceil((1.0 - fraction(now)) * duration).toLong()

  fun consume(now: Long) {
    saved = 0.0
    if (null != startedAt) {
      startedAt = now
    }
  }

  fun reset() {
    saved = 0.0
    startedAt = null
  }
}
