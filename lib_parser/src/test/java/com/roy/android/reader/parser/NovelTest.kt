package com.roy.android.reader.parser

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NovelTest {
  @get:Rule val temp = TemporaryFolder()

  private fun legacyIndex(directory: File, vararg titles: String) {
    val file = File(directory, "index.json")
    val data = JSONObject(file.readText())
    val rows = data.getJSONArray("chapters")
    assertEquals(titles.size, rows.length())
    titles.forEachIndexed { index, title ->
      rows.getJSONArray(index).let {
        it.remove(5)
        it.put(0, title)
      }
    }
    file.writeText(data.toString())
  }

  @Test
  fun recognizesHeadingsAndMetadata() = runBlocking {
    val file = temp.newFile("book.txt")
    file.writeText("\uFEFF《星海》\r\n作者：南风\r\n第一章 风起\n舟行。\n第2章 云涌\n靠岸。")
    val out = temp.newFolder()
    val meta = parseNovel(file, out, file.name)
    val novel = LocalNovel(out)
    assertEquals("星海", meta.title)
    assertEquals("南风", meta.author)
    assertEquals(3, meta.chapters)
    assertEquals("第2章 云涌", novel.chapters.last().title)
    assertTrue(novel.read(1).text.endsWith("舟行。"))
  }

  @Test
  fun keepsUnbrokenTextBounded() = runBlocking {
    val file = temp.newFile("long.txt")
    val original = "月落星沉".repeat(20000)
    file.writeText(original)
    val out = temp.newFolder()
    parseNovel(file, out, file.name)
    val novel = LocalNovel(out)
    assertTrue(novel.chapters.all { 24000 >= it.length })
    assertEquals(novel.chapters.indices.toList(), novel.chapterIndex.starts)
    assertEquals(original, novel.chapters.indices.joinToString("") { novel.read(it).text.replace("\n", "") })
  }

  @Test
  fun groupsLongChaptersWithoutRenumberingStoredPositions() = runBlocking {
    val file = temp.newFile("parts.txt")
    val line = "月".repeat(6000) + "\n"
    val title = "第十七章 倾心"
    val text = "第十六章 注血\n序\n$title\n" + line.repeat(7) + "第十八章 联手\n尾"
    file.writeText(text)
    val out = temp.newFolder()
    val meta = parseNovel(file, out, file.name)
    assertEquals(5, meta.chapters)
    val novel = LocalNovel(out)
    fun checkChapters(book: LocalNovel) {
      assertEquals(text, book.chapters.indices.joinToString("\n") { book.read(it).text })
      assertEquals(listOf("第十六章 注血", title, title, title, "第十八章 联手"), book.chapters.map { it.title })
      book.chapterIndex.let {
        assertEquals(listOf(0, 1, 4), it.starts)
        assertEquals(1, it.start(3))
        assertEquals(1, it.ordinal(2))
        assertEquals(2, it.ordinal(4))
        assertEquals(0, it.adjacent(2, -1))
        assertEquals(4, it.adjacent(2, 1))
        assertEquals(1, it.adjacent(4, -1))
        assertNull(it.adjacent(0, -1))
        assertNull(it.adjacent(4, 1))
      }
    }
    checkChapters(novel)
    legacyIndex(out, "第十六章 注血", title, "$title · 2", "$title · 3", "第十八章 联手")
    val legacy = LocalNovel(out)
    checkChapters(legacy)
    assertEquals(novel.chapters, legacy.chapters)
  }

  @Test
  fun keepsRealNumberedHeadingsEvenAfterALongMatchingChapter() = runBlocking {
    val file = temp.newFile("numbered.txt")
    val title = "第一章 风起"
    val sequel = "$title · 2"
    file.writeText("$title\n" + ("云".repeat(6000) + "\n").repeat(3) + "$sequel\n后续\n$sequel\n尾")
    val out = temp.newFolder()
    parseNovel(file, out, file.name)
    val novel = LocalNovel(out)
    assertEquals(listOf(0, 1, 2), novel.chapterIndex.starts)
    legacyIndex(out, title, sequel, sequel)
    val legacy = LocalNovel(out)
    assertEquals(novel.chapters, legacy.chapters)
    assertEquals(sequel, legacy.chapters[1].title)
  }

  @Test
  fun manualCharsetAndCustomPattern() = runBlocking {
    val file = temp.newFile("legacy.txt")
    file.writeText("上篇\n春意\n下篇\n秋风", charset("GBK"))
    val out = temp.newFolder()
    parseNovel(file, out, file.name, "GBK", "^[上下]篇$")
    assertEquals("下篇\n秋风", LocalNovel(out).read(1).text)
  }

  private fun epub(first: String, second: String): File {
    val file = temp.newFile("novel.epub")
    ZipOutputStream(file.outputStream()).use { zip ->
      fun entry(path: String, text: String) {
        zip.let {
          it.putNextEntry(ZipEntry(path))
          it.write(text.toByteArray())
          it.closeEntry()
        }
      }
      entry("META-INF/container.xml", """<container><rootfile full-path="O/book.opf"/></container>""")
      entry("O/book.opf", """<package><metadata><dc:title>月光</dc:title></metadata><manifest>
        <item id="b" href="b.xhtml" media-type="application/xhtml+xml"/><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/>
        </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
      entry("O/b.xhtml", "<html><body>$second</body></html>")
      entry("O/a.xhtml", "<html><body>$first</body></html>")
      entry("image", "data")
      entry("../outside", "never extracted")
    }
    return file
  }

  @Test
  fun epubSplitsShareOneFallbackTitleAndKeepAnchorsInTheirOriginalSection() = runBlocking {
    val paragraph = "<p>" + "星".repeat(18000) + "</p>"
    val file = epub(paragraph + """<p id="more">""" + "月".repeat(8000) + "</p>", "<p>尾</p>")
    val out = temp.newFolder()
    parseNovel(file, out, file.name)
    fun checkChapters() {
      val book = LocalNovel(out)
      assertEquals(listOf(0, 2), book.chapterIndex.starts)
      assertEquals(listOf("1", "1", "2"), book.chapters.map { it.title })
      assertEquals(Position(1, 0), book.link("O/a.xhtml#more"))
      assertTrue(book.read(1).text.startsWith("月"))
    }
    checkChapters()
    legacyIndex(out, "", "", "")
    checkChapters()
  }

  @Test
  fun readsSpineOrderLinksAndImageWithoutExtractingPaths() = runBlocking {
    val file = epub("""<h1>星</h1><img src="../image"/><a href="b.xhtml#end">继续</a>""", """<p id="end">终章</p>""")
    val out = temp.newFolder()
    val meta = parseNovel(file, out, file.name)
    val novel = LocalNovel(out)
    assertEquals("月光", meta.title)
    assertEquals("星", novel.chapters.first().title)
    assertEquals(Position(1, 0), novel.link(novel.read(0).styles.first { "link" == it.type }.value))
    assertTrue(novel.read(0).styles.any { "image" == it.type })
    assertTrue(!File(temp.root, "outside").exists())
  }
}
