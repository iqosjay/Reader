package com.roy.android.reader.parser

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.mozilla.universalchardet.UniversalDetector

private val heading = Regex("""^(?:第[零〇一二三四五六七八九十百千万两壹贰叁肆伍陆柒捌玖拾佰仟\d０-９]+\s*[回章卷节部篇集幕话]|卷[一二三四五六七八九十\d]+|序章|楔子|引子|尾声|后记|番外|终章|chapter\s+\d+|\d{1,6}[、.．]\s*).{0,75}$""", RegexOption.IGNORE_CASE)

internal fun detect(sample: ByteArray): String {
  if (2 <= sample.size) {
    when ((sample[0].toInt() and 255) * 256 + (sample[1].toInt() and 255)) {
      0xfffe -> return TextEncoding.UTF_16LE
      0xfeff -> return TextEncoding.UTF_16BE
    }
  }
  val detector = UniversalDetector(null)
  detector.handleData(sample, 0, sample.size)
  detector.dataEnd()
  val guessed = detector.detectedCharset.orEmpty().uppercase()
  if (guessed.startsWith(TextEncoding.UTF_16)) {
    return guessed
  }
  // The final multibyte character may straddle the sample boundary.
  val decoder = Charsets.UTF_8.newDecoder()
  if (!decoder.decode(ByteBuffer.wrap(sample), java.nio.CharBuffer.allocate(sample.size), false).isError) {
    return TextEncoding.UTF_8
  }
  return if (TextEncoding.BIG5.equals(guessed, ignoreCase = true)) {
    TextEncoding.BIG5
  } else {
    TextEncoding.GB18030
  }
}

internal suspend fun parseText(source: File, writer: BookWriter, name: String, encoding: String, pattern: String): Metadata {
  val sample = source.inputStream().use { input ->
    val data = ByteArray(65536)
    data.copyOf(input.read(data).coerceAtLeast(0))
  }
  val charset = Charset.forName(encoding.ifBlank { detect(sample) })
  val matcher = if (pattern.isBlank()) heading else Regex(pattern)
  val prefix = String(sample, charset).removePrefix("\uFEFF").take(3000)
  if (prefix.contains('\u0000')) {
    throw ParseFailure(R.string.parse_encoding)
  }
  val title = Regex("""(?m)^\s*(?:书名[：:]\s*|《)([^》\r\n]{1,80})""").find(prefix)?.groupValues?.get(1) ?: name
  val author = Regex("""(?m)(?:作\s*者|著者)\s*[：:]\s*([^\r\n]{1,40})""").find(prefix)?.groupValues?.get(1).orEmpty()
  var section = ""
  var continuation = false
  val body = StringBuilder()
  fun flush() {
    if (body.isNotEmpty()) {
      writer.add(section, body.toString().trimEnd(), continuation = continuation)
      // Without a heading, the numbered fallback sections are the only navigation available.
      continuation = section.isNotEmpty()
      body.clear()
    }
  }
  val context = currentCoroutineContext()
  val line = StringBuilder()
  fun accept() {
    val value = line.toString().trim().trimStart('\uFEFF').trim()
    line.clear()
    if (value.isEmpty()) {
      return
    }
    if (100 >= value.length && matcher.containsMatchIn(value)) {
      flush()
      section = value
      continuation = false
    } else if (24000 < body.length + value.length) {
      flush()
    }
    body.append(value).append('\n')
  }
  source.bufferedReader(charset).use { reader ->
    val block = CharArray(16384)
    while (true) {
      context.ensureActive()
      val length = reader.read(block)
      if (0 > length) {
        break
      }
      for (index in 0 until length) {
        val c = block[index]
        if ('\r' == c || '\n' == c) {
          accept()
        } else if (!c.isISOControl() || '\t' == c) {
          line.append(c)
          if (8192 <= line.length && !c.isHighSurrogate()) {
            accept()
          }
        }
      }
    }
    accept()
    flush()
  }
  return writer.finish(title, author, charset.name())
}
