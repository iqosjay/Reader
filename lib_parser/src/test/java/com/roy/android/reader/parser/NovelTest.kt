package com.roy.android.reader.parser

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NovelTest {
  @get:Rule val temp = TemporaryFolder()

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
    assertEquals(original, novel.chapters.indices.joinToString("") { novel.read(it).text.replace("\n", "") })
  }

  @Test
  fun manualCharsetAndCustomPattern() = runBlocking {
    val file = temp.newFile("legacy.txt")
    file.writeText("上篇\n春意\n下篇\n秋风", charset("GBK"))
    val out = temp.newFolder()
    parseNovel(file, out, file.name, "GBK", "^[上下]篇$")
    assertEquals("下篇\n秋风", LocalNovel(out).read(1).text)
  }

  @Test
  fun readsSpineOrderLinksAndImageWithoutExtractingPaths() = runBlocking {
    val file = temp.newFile("novel.epub")
    ZipOutputStream(file.outputStream()).use { zip ->
      fun entry(path: String, text: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(text.toByteArray())
        zip.closeEntry()
      }
      entry("META-INF/container.xml", """<container><rootfile full-path="O/book.opf"/></container>""")
      entry("O/book.opf", """<package><metadata><dc:title>月光</dc:title></metadata><manifest>
        <item id="b" href="b.xhtml" media-type="application/xhtml+xml"/><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/>
        </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
      entry("O/b.xhtml", """<html><body><p id="end">终章</p></body></html>""")
      entry("O/a.xhtml", """<html><body><h1>星</h1><img src="../image"/><a href="b.xhtml#end">继续</a></body></html>""")
      entry("image", "data")
      entry("../outside", "never extracted")
    }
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
