package com.roy.android.reader.reader

import com.roy.android.reader.parser.Section
import com.roy.android.reader.parser.Style

private const val NUMERALS = "零〇一二三四五六七八九十百千万萬两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟0-9０-９"
private val chapterOrdinal = Regex(
  """[\p{Zs}\t]*(?:第[$NUMERALS]+[\p{Zs}\t]*[回章卷节節部篇集幕话話]|卷[$NUMERALS]++)(?=[\p{L}\p{N}])"""
)

private fun String.chapterGap(start: Int): Int? = chapterOrdinal.matchAt(this, start)?.range?.last?.plus(1)

internal fun String.spacedChapterTitle(): String {
  val gap = chapterGap(0) ?: return this
  return substring(0, gap) + " " + substring(gap)
}

internal fun Section.typesetHeadings(title: String, content: String, offsets: IntArray): Pair<String, List<IntRange>> {
  val gaps = mutableListOf<Int>()
  val ranges = headingParagraphs(title, content, offsets).map { range ->
    val start = range.first + gaps.size
    content.chapterGap(range.first)?.let { gaps.add(it) }
    start..(range.last + gaps.size)
  }
  if (gaps.isEmpty()) {
    return content to ranges
  }

  // Extend the cleanup map so bookmarks, selections and EPUB styles still use source positions.
  var shift = 0
  for (index in offsets.indices) {
    while (shift < gaps.size && gaps[shift] <= offsets[index]) {
      ++shift
    }
    offsets[index] += shift
  }
  val display = buildString(content.length + gaps.size) {
    var from = 0
    for (gap in gaps) {
      append(content, from, gap)
      append(' ')
      from = gap
    }
    append(content, from, content.length)
  }
  return display to ranges
}

internal fun Section.headingParagraphs(title: String, content: String, offsets: IntArray): List<IntRange> {
  val headings = styles.filter { Style.HEADING == it.type }.sortedBy { it.start }
  val result = mutableListOf<IntRange>()
  fun include(start: Int, end: Int) {
    val first = offsets[start]
    var limit = offsets[end]
    if (first >= limit || (0 < first && '\n' != content[first - 1])) {
      return
    }
    // A cleanup rule can remove the line break. Never center the following body paragraph with the heading.
    if ('\n' != content[limit - 1] && limit < content.length) {
      if ('\n' != content[limit]) {
        return
      }
      ++limit
    }
    if (content.substring(first, limit).isNotBlank() && (result.isEmpty() || result.last().last < first)) {
      result.add(first until limit)
    }
  }
  if (headings.isEmpty()) {
    if (title.isNotBlank() && text.startsWith(title) && (text.length == title.length || '\n' == text[title.length])) {
      include(0, title.length)
    }
  } else {
    for (heading in headings) {
      include(heading.start, heading.end)
    }
  }
  return result
}
