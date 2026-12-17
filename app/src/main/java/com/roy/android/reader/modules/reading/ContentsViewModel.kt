package com.roy.android.reader.modules.reading

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.parser.Novel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class ContentsViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    val content = repo.novel(args.getString("book").orEmpty())
    val chapter = args.getInt("chapter")
    emitAll(query.map { content.contentsRows(chapter, it) })
  }
}

internal fun Novel.contentsRows(chapter: Int, query: String): List<Row> {
  val needle = query.trim()
  val index = chapterIndex
  val selected = index.start(chapter)
  return index.starts.mapNotNull { start ->
    val title = chapters[start].title
    if (title.contains(needle, true)) {
      Row("jump:$start:0", title, selected = start == selected)
    } else {
      null
    }
  }
}
