package com.roy.android.reader.modules.reading

import com.roy.android.reader.parser.LocalNovel
import com.roy.android.reader.parser.parseNovel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ContentsRowsTest {
  @get:Rule val temp = TemporaryFolder()

  @Test
  fun selectionAndSearchUseOriginalChaptersButJumpsUseStoredPositions() = runBlocking {
    val source = temp.newFile("novel.txt")
    val body = "月落星沉。\n".repeat(5000)
    source.writeText("第一章 云起\n${body}第二章 风至\n归来。")
    val directory = temp.newFolder()
    parseNovel(source, directory, source.name, "UTF-8")
    val novel = LocalNovel(directory)
    val rows = novel.contentsRows(1, "")
    assertEquals(listOf("第一章 云起", "第二章 风至"), rows.map { it.title })
    assertEquals(listOf("jump:0:0", "jump:2:0"), rows.map { it.key })
    assertTrue(rows.first().selected)
    assertFalse(rows.last().selected)
    assertEquals(listOf(rows.first()), novel.contentsRows(1, " 云起 "))
    assertTrue(novel.contentsRows(2, "风至").single().selected)
    assertTrue(novel.contentsRows(1, "· 2").isEmpty())
  }
}
