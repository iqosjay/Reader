package com.roy.android.reader.parser

import java.io.File
import java.io.RandomAccessFile
import org.json.JSONArray
import org.json.JSONObject

private const val INDEX_FILE = "index.json"
private const val TEXT_FILE = "text"
private const val READ_ONLY = "r"
private const val FIELD_CHAPTERS = "chapters"
private const val FIELD_ANCHORS = "anchors"

private fun File.stylesFile(index: Int) = File(this, "$index.json")

data class Position(val chapter: Int = 0, val offset: Int = 0)
data class Chapter(val title: String, val start: Long, val bytes: Int, val length: Int, val path: String, val continuation: Boolean = false)

data class Style(val start: Int, val end: Int, val type: String, val value: String = "") {
  // Existing indexes persist these values verbatim.
  companion object {
    const val ANCHOR = "anchor"
    const val IMAGE = "image"
    const val BOLD = "bold"
    const val ITALIC = "italic"
    const val HEADING = "heading"
    const val UNDERLINE = "underline"
    const val LINK = "link"
  }
}

data class Section(val text: String, val styles: List<Style>)
data class Metadata(val title: String, val author: String, val encoding: String, val chapters: Int)

interface Novel {
  val chapters: List<Chapter>
  val chapterIndex: ChapterIndex get() = ChapterIndex(chapters)
  fun read(index: Int): Section
  fun link(target: String): Position?
  fun image(key: String): File?
}

class ParseFailure(val messageId: Int, val detail: String = "") : IllegalArgumentException()

class LocalNovel(
  private val directory: File,
  fallback: (Int, Boolean) -> String = { index, _ -> (index + 1).toString() }
) : Novel {
  companion object {
    const val COVER_FILE = "cover"
    internal const val IMAGE_PREFIX = "img"
    private val imageKey = Regex("$IMAGE_PREFIX[0-9]+")
  }

  private val data = JSONObject(File(directory, INDEX_FILE).readText())
  override val chapters = readChapters(data.getJSONArray(FIELD_CHAPTERS), fallback)
  override val chapterIndex = ChapterIndex(chapters)

  private fun readChapters(rows: JSONArray, fallback: (Int, Boolean) -> String): List<Chapter> {
    val input = lazy(LazyThreadSafetyMode.NONE) { RandomAccessFile(File(directory, TEXT_FILE), READ_ONLY) }
    val sections = ArrayList<Chapter>(rows.length())
    var first = 0
    var ordinal = -1
    try {
      for (index in 0 until rows.length()) {
        val row = rows.getJSONArray(index)
        val part = Chapter(row.getString(0), row.getLong(1), row.getInt(2), row.getInt(3), row.getString(4))
        val continuation = when {
          0 == index       -> false
          5 < row.length() -> row.getBoolean(5)
          else             -> part.legacyContinuation(sections.last(), rows.getJSONArray(first).getString(0), index - first + 1, input)
        }
        if (continuation) {
          sections.add(part.copy(title = sections[first].title, continuation = true))
        } else {
          first = index
          ++ordinal
          val chapter = if (part.title.isBlank()) {
            part.copy(title = fallback(ordinal, part.path.isNotEmpty()))
          } else {
            part
          }
          sections.add(chapter)
        }
      }
    } finally {
      if (input.isInitialized()) {
        input.value.close()
      }
    }
    return sections
  }

  private fun Chapter.legacyContinuation(previous: Chapter, original: String, part: Int, input: Lazy<RandomAccessFile>): Boolean {
    // EPUB split at a newline in the second half. TXT buffered at most one more 8,193-unit line.
    val minimum = if (path.isEmpty()) { 24000 - 8193 } else { 12001 }
    if (previous.path != path || start != previous.start + previous.bytes || previous.length !in minimum..24000) {
      return false
    }
    if (original.isBlank()) {
      return path.isNotEmpty() && title.isBlank()
    }
    if (title != "$original · $part".take(150)) {
      return false
    }
    if (path.isNotEmpty()) {
      return true
    }
    // Legacy TXT kept real headings in the body. Inspect only a candidate's first line
    // so an author's own " · 2" survives even after a long chapter with a matching title.
    val heading = title.toByteArray()
    if (bytes < heading.size) {
      return true
    }
    val expected = if (bytes == heading.size) { heading } else { heading + '\n'.code.toByte() }
    val prefix = ByteArray(expected.size)
    input.value.let {
      it.seek(start)
      it.readFully(prefix)
    }
    return !prefix.contentEquals(expected)
  }

  override fun read(index: Int): Section {
    val chapter = chapters[index]
    val content = ByteArray(chapter.bytes)
    RandomAccessFile(File(directory, TEXT_FILE), READ_ONLY).use {
      it.seek(chapter.start)
      it.readFully(content)
    }
    val ranges = directory.stylesFile(index)
    val styles = if (ranges.exists()) {
      val list = JSONArray(ranges.readText())
      List(list.length()) { i ->
        val row = list.getJSONArray(i)
        Style(row.getInt(0), row.getInt(1), row.getString(2), row.getString(3))
      }
    } else {
      emptyList()
    }
    return Section(String(content, Charsets.UTF_8), styles)
  }

  override fun link(target: String): Position? {
    val location = data.getJSONObject(FIELD_ANCHORS).optJSONArray(target)
    if (null != location) {
      return Position(location.getInt(0), location.getInt(1))
    }
    val index = chapters.indexOfFirst { target.substringBefore('#') == it.path }
    return if (0 <= index) { Position(index) } else { null }
  }

  override fun image(key: String): File? {
    if (!key.matches(imageKey)) {
      return null
    }
    return File(directory, key).takeIf { it.isFile }
  }
}

internal class BookWriter(val directory: File) : AutoCloseable {
  private val output = File(directory, TEXT_FILE).outputStream().buffered()
  private val chapters = JSONArray()
  private val anchors = JSONObject()
  private var bytes = 0L
  val count get() = chapters.length()

  fun add(title: String, body: String, path: String = "", styles: List<Style> = emptyList(), continuation: Boolean = false) {
    if (body.isBlank()) {
      return
    }
    if (100000 <= count) {
      throw ParseFailure(R.string.parse_too_many)
    }
    val content = body.toByteArray()
    if (styles.isNotEmpty()) {
      val spans = JSONArray()
      for (span in styles) {
        if (Style.ANCHOR == span.type) {
          anchors.put(span.value, JSONArray().put(count).put(span.start))
        } else {
          spans.put(JSONArray().put(span.start).put(span.end).put(span.type).put(span.value))
        }
      }
      directory.stylesFile(count).writeText(spans.toString())
    }
    chapters.put(JSONArray().put(title.take(150)).put(bytes).put(content.size).put(body.length).put(path).put(continuation))
    output.write(content)
    bytes += content.size
  }

  fun finish(title: String, author: String, encoding: String): Metadata {
    if (0 == count) {
      throw ParseFailure(R.string.parse_empty)
    }
    val index = JSONObject().put(FIELD_CHAPTERS, chapters).put(FIELD_ANCHORS, anchors)
    File(directory, INDEX_FILE).writeText(index.toString())
    return Metadata(title.trim().take(150), author.trim().take(100), encoding, count)
  }

  override fun close() = output.close()
}

suspend fun parseNovel(source: File, directory: File, name: String, encoding: String = TextEncoding.AUTO, pattern: String = ""): Metadata {
  directory.mkdirs()
  return BookWriter(directory).use { writer ->
    if (name.endsWith(NovelFormat.EPUB_SUFFIX, true)) {
      EpubParser(source, writer).parse(name.dropLast(NovelFormat.EPUB_SUFFIX.length))
    } else {
      parseText(source, writer, name.substringBeforeLast('.'), encoding, pattern)
    }
  }
}
