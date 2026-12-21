package com.roy.android.reader.modules.reading

import android.os.Bundle
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.parser.Novel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

internal object LocationRowKeys {
  const val SEARCH_LIMIT = "#limit"
  const val JUMP_PREFIX = "jump:"

  fun jump(chapter: Int, offset: Int) = "$JUMP_PREFIX$chapter:$offset"
}

class ContentsPresenter : ListPresenter() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    val content = repo.novel(args.getString(PageArgs.BOOK).orEmpty())
    val chapter = args.getInt(PageArgs.CHAPTER)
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
      Row(LocationRowKeys.jump(start, 0), title, selected = start == selected)
    } else {
      null
    }
  }
}
