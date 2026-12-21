package com.roy.android.reader.parser

/** Positions, bookmarks and EPUB anchors keep using physical sections even when the contents group several into one chapter. */
class ChapterIndex(chapters: List<Chapter>) {
  private val sectionCount = chapters.size
  val starts: List<Int> = chapters.indices.filter { 0 == it || !chapters[it].continuation }

  fun ordinal(index: Int): Int {
    if (index !in 0 until sectionCount) {
      return -1
    }
    val found = starts.binarySearch(index)
    return if (0 <= found) { found } else { -found - 2 }
  }

  fun start(index: Int): Int = starts.getOrNull(ordinal(index)) ?: -1

  fun adjacent(index: Int, change: Int): Int? {
    val current = ordinal(index)
    return if (0 <= current) { starts.getOrNull(current + change) } else { null }
  }
}
