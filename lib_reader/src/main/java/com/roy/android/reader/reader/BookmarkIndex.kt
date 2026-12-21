package com.roy.android.reader.reader

import com.roy.android.reader.parser.Position

internal class BookmarkIndex(positions: List<Position>) {
  private val chapters = positions.groupBy({ it.chapter }, { it.offset }).mapValues { it.value.sorted() }
  val isEmpty get() = chapters.isEmpty()

  // A scroll frame only needs the first bookmark at or after the visible line.
  fun first(chapter: Int, start: Int, end: Int): Int? {
    val offsets = chapters[chapter] ?: return null
    val index = offsets.binarySearch(start)
    val next = if (0 > index) { -index - 1 } else { index }
    return offsets.getOrNull(next)?.takeIf { it < end }
  }
}
