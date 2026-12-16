package com.roy.android.reader.parser

import java.io.File
import java.io.RandomAccessFile
import org.json.JSONArray
import org.json.JSONObject

data class Position(val chapter: Int = 0, val offset: Int = 0)
data class Chapter(val title: String, val start: Long, val bytes: Int, val length: Int, val path: String)
data class Style(val start: Int, val end: Int, val type: String, val value: String = "")
data class Section(val text: String, val styles: List<Style>)
data class Metadata(val title: String, val author: String, val encoding: String, val chapters: Int)

interface Novel {
  val chapters: List<Chapter>
  fun read(index: Int): Section
  fun link(target: String): Position?
  fun image(key: String): File?
}

class ParseFailure(val messageId: Int, val detail: String = "") : IllegalArgumentException()

class LocalNovel(
  private val directory: File,
  fallback: (Int, Boolean) -> String = { index, _ -> (index + 1).toString() }
) : Novel {
  private val data = JSONObject(File(directory, "index.json").readText())
  override val chapters: List<Chapter> = data.getJSONArray("chapters").let { array ->
    List(array.length()) { index ->
      val row = array.getJSONArray(index)
      val path = row.getString(4)
      val title = row.getString(0).ifBlank { fallback(index, path.isNotEmpty()) }
      Chapter(title, row.getLong(1), row.getInt(2), row.getInt(3), path)
    }
  }

  override fun read(index: Int): Section {
    val chapter = chapters[index]
    val content = ByteArray(chapter.bytes)
    RandomAccessFile(File(directory, "text"), "r").use {
      it.seek(chapter.start)
      it.readFully(content)
    }
    val ranges = File(directory, "$index.json")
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
    val location = data.getJSONObject("anchors").optJSONArray(target)
    if (null != location) {
      return Position(location.getInt(0), location.getInt(1))
    }
    val index = chapters.indexOfFirst { target.substringBefore('#') == it.path }
    return if (0 <= index) Position(index) else null
  }

  override fun image(key: String): File? {
    if (!key.matches(Regex("img[0-9]+"))) {
      return null
    }
    return File(directory, key).takeIf { it.isFile }
  }
}

internal class BookWriter(val directory: File) : AutoCloseable {
  private val output = File(directory, "text").outputStream().buffered()
  private val chapters = JSONArray()
  private val anchors = JSONObject()
  private var bytes = 0L
  val count get() = chapters.length()

  fun add(title: String, body: String, path: String = "", styles: List<Style> = emptyList()) {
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
        if ("anchor" == span.type) {
          anchors.put(span.value, JSONArray().put(count).put(span.start))
        } else {
          spans.put(JSONArray().put(span.start).put(span.end).put(span.type).put(span.value))
        }
      }
      File(directory, "$count.json").writeText(spans.toString())
    }
    chapters.put(JSONArray().put(title.take(150)).put(bytes).put(content.size).put(body.length).put(path))
    output.write(content)
    bytes += content.size
  }

  fun finish(title: String, author: String, encoding: String): Metadata {
    if (0 == count) {
      throw ParseFailure(R.string.parse_empty)
    }
    val index = JSONObject().put("chapters", chapters).put("anchors", anchors)
    File(directory, "index.json").writeText(index.toString())
    return Metadata(title.trim().take(150), author.trim().take(100), encoding, count)
  }

  override fun close() = output.close()
}

suspend fun parseNovel(source: File, directory: File, name: String, encoding: String = "", pattern: String = ""): Metadata {
  directory.mkdirs()
  return BookWriter(directory).use { writer ->
    if (name.endsWith(".epub", true)) {
      EpubParser(source, writer).parse(name.dropLast(5))
    } else {
      parseText(source, writer, name.substringBeforeLast('.'), encoding, pattern)
    }
  }
}
