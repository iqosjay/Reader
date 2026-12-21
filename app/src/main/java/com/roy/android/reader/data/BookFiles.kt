package com.roy.android.reader.data

import com.roy.android.reader.parser.LocalNovel

// Import, recovery and backup must agree on the names of each book's files.
internal object BookFiles {
  const val LIBRARY = "library"
  const val SOURCE = "source"
  const val COVER = "cover"
  const val CONTENT = "content"
  const val CONTENT_COVER = "$CONTENT/${LocalNovel.COVER_FILE}"
  const val PREVIOUS_CONTENT = "old"
  const val NEW_CONTENT = "new"
  const val PENDING_PREFIX = "pending-"
  val idPattern = Regex("[a-f0-9]{64}")

  const val FONT = "reading.font"
  const val TEXTURE = "paper"
  const val PREVIOUS_TEXTURE = "reading-paper-undo"
  const val TEMP_SUFFIX = ".tmp"
}
