package com.roy.android.reader.parser

object NovelFormat {
  // The encoding column stores this marker for EPUB books and a charset name for TXT.
  const val EPUB = "EPUB"
  const val EPUB_EXTENSION = "epub"
  const val TXT_EXTENSION = "txt"
  const val EPUB_SUFFIX = ".$EPUB_EXTENSION"
  const val TXT_SUFFIX = ".$TXT_EXTENSION"
}

object TextEncoding {
  const val AUTO = ""
  const val UTF_8 = "UTF-8"
  const val UTF_16 = "UTF-16"
  const val UTF_16LE = "UTF-16LE"
  const val UTF_16BE = "UTF-16BE"
  const val GBK = "GBK"
  const val GB18030 = "GB18030"
  const val BIG5 = "Big5"
}
