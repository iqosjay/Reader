package com.roy.android.reader.parser

import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.parser.Tag

private const val CONTAINER_FILE = "META-INF/container.xml"

private data class Resource(val path: String, val type: String, val properties: String)

private fun resolve(base: String, ref: String): String {
  val relative = URLDecoder.decode(ref.replace("+", "%2B"), TextEncoding.UTF_8)
  if (relative.startsWith('#')) {
    return base + relative
  }
  val parts = mutableListOf<String>()
  val parent = if (relative.startsWith('/')) { "" } else { base.substringBeforeLast('/', "") }
  for (part in "$parent/$relative".split('/')) {
    when (part) {
      "", "." -> continue
      ".."    -> if (parts.isNotEmpty()) {
        parts.removeAt(parts.lastIndex)
      }
      else    -> parts.add(part)
    }
  }
  return parts.joinToString("/")
}

internal class EpubParser(private val file: File, private val writer: BookWriter) {
  private lateinit var zip: ZipFile
  private val images = mutableMapOf<String, String>()
  private val names = mutableMapOf<String, String>()
  private var expanded = 0L

  // Keep untrusted entry names inside the ZIP. Only generated names reach the filesystem.
  private fun bytes(path: String, limit: Int): ByteArray {
    val entry = zip.getEntry(path) ?: throw ParseFailure(R.string.parse_missing, path)
    if (entry.size !in 0L..limit.toLong()) {
      throw ParseFailure(R.string.parse_entry_size)
    }
    expanded += entry.size
    if (512L * 1024 * 1024 < expanded) {
      throw ParseFailure(R.string.parse_book_size)
    }
    return zip.getInputStream(entry).use { stream ->
      val result = ByteArray(entry.size.toInt())
      java.io.DataInputStream(stream).readFully(result)
      result
    }
  }

  private fun xml(path: String): Document {
    val input = ByteArrayInputStream(bytes(path, 8 * 1024 * 1024))
    return Jsoup.parse(input, null, "", Parser.xmlParser())
  }

  private fun image(path: String): String {
    if (null == zip.getEntry(path)) {
      return ""
    }
    return images.getOrPut(path) {
      val key = "${LocalNovel.IMAGE_PREFIX}${images.size}"
      File(writer.directory, key).writeBytes(bytes(path, 16 * 1024 * 1024))
      key
    }
  }

  suspend fun parse(fallback: String): Metadata = ZipFile(file).use { archive ->
    zip = archive
    val opf = requireNotNull(xml(CONTAINER_FILE).selectFirst("rootfile")).attr("full-path")
    val pkg = xml(opf)
    val title = pkg.selectFirst("dc|title, metadata > title")?.text().orEmpty().ifBlank { fallback }
    val author = pkg.select("dc|creator, metadata > creator").eachText().joinToString("、")
    val manifest = pkg.select("manifest > item").associate {
      it.id() to Resource(resolve(opf, it.attr("href")), it.attr("media-type"), it.attr("properties"))
    }
    val coverId = pkg.selectFirst("meta[name=cover]")?.attr("content")
    val cover = manifest[coverId] ?: manifest.values.firstOrNull { it.properties.contains("cover-image") }
    if (null != cover && cover.type.startsWith("image/")) {
      val key = image(cover.path)
      if (key.isNotEmpty()) {
        File(writer.directory, key).copyTo(File(writer.directory, LocalNovel.COVER_FILE), true)
      }
    }
    for (item in manifest.values) {
      if (item.properties.split(' ').contains("nav") && null != zip.getEntry(item.path)) {
        for (anchor in xml(item.path).select("nav a[href]")) {
          names.putIfAbsent(resolve(item.path, anchor.attr("href")).substringBefore('#'), anchor.text())
        }
      } else if (item.type.endsWith("ncx+xml") && null != zip.getEntry(item.path)) {
        for (point in xml(item.path).select("navPoint")) {
          val href = point.selectFirst("content")?.attr("src") ?: continue
          names.putIfAbsent(resolve(item.path, href).substringBefore('#'), point.selectFirst("navLabel")?.text().orEmpty())
        }
      }
    }
    for (ref in pkg.select("spine > itemref")) {
      currentCoroutineContext().ensureActive()
      val item = manifest[ref.attr("idref")] ?: continue
      if (item.type.contains("html")) {
        extract(item.path)
      }
    }
    writer.finish(title, author, NovelFormat.EPUB)
  }

  private fun extract(path: String) {
    val doc = xml(path)
    val root = doc.selectFirst("body") ?: return
    root.select("script, style, noscript, iframe, object, audio, video").remove()
    val title = names[path].orEmpty().ifBlank {
      doc.selectFirst("h1, h2, h3")?.text().orEmpty().ifBlank {
        doc.selectFirst("title")?.text().orEmpty()
      }
    }
    val text = StringBuilder()
    val styles = mutableListOf<Style>()
    fun lineBreak() {
      if (text.isNotEmpty() && '\n' != text.last()) {
        text.append('\n')
      }
    }
    fun visit(node: Node, depth: Int) {
      if (128 < depth) {
        return
      }
      if (node is TextNode) {
        val value = node.text()
        if (value.isNotBlank() || " " == value && text.isNotEmpty() && '\n' != text.last()) {
          text.append(value)
        }
        return
      }
      if (node !is Element) {
        return
      }
      val tag = node.normalName()
      // XML parsing preserves EPUB markup but does not assign HTML block semantics.
      val block = Tag.valueOf(tag).isBlock
      if (block || "br" == tag) {
        lineBreak()
      }
      val start = text.length
      if (node.id().isNotBlank()) {
        styles.add(Style(start, start, Style.ANCHOR, "$path#${node.id()}"))
      }
      if ("img" == tag || "image" == tag) {
        val key = image(resolve(path, node.attr("src").ifBlank { node.attr("xlink:href") }))
        if (key.isNotBlank()) {
          text.append('\uFFFC')
          styles.add(Style(start, text.length, Style.IMAGE, key))
        }
      }
      for (child in node.childNodes()) {
        visit(child, depth + 1)
      }
      if (text.length > start) {
        val end = text.length
        when (tag) {
          "b", "strong"    -> styles.add(Style(start, end, Style.BOLD))
          "i", "em"        -> styles.add(Style(start, end, Style.ITALIC))
          "h1", "h2", "h3" -> styles.add(Style(start, end, Style.HEADING))
          "u"              -> styles.add(Style(start, end, Style.UNDERLINE))
          "a"              -> styles.add(Style(start, end, Style.LINK, resolve(path, node.attr("href"))))
        }
      }
      if (block) {
        lineBreak()
      }
    }
    visit(root, 0)
    var offset = 0
    val first = writer.count
    while (offset < text.length) {
      var end = (offset + 24000).coerceAtMost(text.length)
      if (end < text.length) {
        val newline = text.lastIndexOf('\n', end - 1)
        if (offset + 12000 <= newline) {
          end = newline + 1
        } else if (text[end].isLowSurrogate()) {
          --end
        }
      }
      val ranges = styles.filter { it.start < end && (offset < it.end || Style.ANCHOR == it.type && offset == it.start) }
        .map { it.copy(start = maxOf(0, it.start - offset), end = minOf(end, it.end) - offset) }
      writer.add(title, text.substring(offset, end), path, ranges, continuation = first < writer.count)
      offset = end
    }
  }
}
