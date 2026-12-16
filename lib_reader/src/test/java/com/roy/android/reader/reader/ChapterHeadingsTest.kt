package com.roy.android.reader.reader

import com.roy.android.reader.parser.Section
import com.roy.android.reader.parser.Style
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterHeadingsTest {
  private fun Section.ranges(title: String) = headingParagraphs(title, text, IntArray(text.length + 1) { it })

  @Test
  fun spaceOnlySeparatesAnOrdinalFromAnAttachedTitle() {
    assertEquals("第一章 你好 GPT", "第一章你好 GPT".spacedChapterTitle())
    assertEquals("第131章 阿炳的勇敢", "第131章阿炳的勇敢".spacedChapterTitle())
    assertEquals("第２３節 伏擊", "第２３節伏擊".spacedChapterTitle())
    assertEquals("卷十二 归来", "卷十二归来".spacedChapterTitle())
    for (title in listOf("第一章", "卷十二", "第一章 你好", "第一章　你好", "第一章：你好", "第一章《你好》", "回顾第一章你好")) {
      assertEquals(title, title.spacedChapterTitle())
    }
  }

  @Test
  fun txtSpacingPreservesBodyAndSourceCoordinatesAfterCleanup() {
    val source = Section("①你好\n第一章你好", emptyList())
    val offsets = intArrayOf(0, 3, 4, 5, 6, 7, 8, 9, 10, 11)
    val (text, ranges) = source.typesetHeadings("①你好", "第一章你好\n第一章你好", offsets)
    assertEquals("第一章 你好\n第一章你好", text)
    assertEquals(listOf(0..6), ranges)
    assertArrayEquals(intArrayOf(0, 4, 5, 6, 7, 8, 9, 10, 11, 12), offsets)
    assertEquals("你好", text.substring(offsets[1], offsets[3]))
  }

  @Test
  fun epubSpacingTracksMultipleHeadingsAndInlineStyles() {
    val source = Section("序\n第１節甲\n正文\n第二章乙", listOf(
      Style(10, 14, "heading"),
      Style(2, 6, "heading"),
      Style(5, 6, "bold")
    ))
    val offsets = IntArray(source.text.length + 1) { it }
    val (text, ranges) = source.typesetHeadings("序", source.text, offsets)
    assertEquals("序\n第１節 甲\n正文\n第二章 乙", text)
    assertEquals(listOf(2..7, 11..15), ranges)
    assertEquals("甲", text.substring(offsets[5], offsets[6]))
    assertEquals("正文", text.substring(offsets[7], offsets[9]))
    assertEquals("乙", text.substring(offsets[13], offsets[14]))
  }

  @Test
  fun txtTitleIncludesOnlyItsOwnParagraph() {
    val title = "第二十三章 伏击"
    val source = Section("$title\n黑夜之中，荒山之上。", emptyList())
    assertEquals(listOf(0..title.length), source.ranges(title))
    assertEquals(listOf(title.indices), Section(title, emptyList()).ranges(title))
    assertTrue(source.ranges("第二十三章").isEmpty())
    assertTrue(source.ranges("第二十三章 伏击 · 2").isEmpty())
  }

  @Test
  fun epubHeadingsCanFollowBodyTextAndContainInlineStyles() {
    val source = Section("前言\n第一节\n正文\n第二节\n结语", listOf(
      Style(10, 14, "heading"),
      Style(3, 5, "bold"),
      Style(3, 6, "heading")
    ))
    assertEquals(listOf(3..6, 10..13), source.ranges("前言"))
  }

  @Test
  fun usesRenderedOffsetsAfterTextReplacement() {
    val source = Section("第一章\n正文", emptyList())
    val offsets = intArrayOf(0, 0, 0, 1, 2, 3, 4)
    assertEquals(listOf(0..1), source.headingParagraphs("第一章", "一\n正文", offsets))
    assertTrue(source.headingParagraphs("第一章", "\n正文", intArrayOf(0, 0, 0, 0, 1, 2, 3)).isEmpty())
    assertTrue(source.headingParagraphs("第一章", "第一章正文", intArrayOf(0, 1, 2, 3, 3, 4, 5)).isEmpty())
  }
}
