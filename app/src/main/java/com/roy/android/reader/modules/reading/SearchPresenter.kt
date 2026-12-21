package com.roy.android.reader.modules.reading

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.parser.Novel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class SearchPresenter : ListPresenter() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    val novel = repo.novel(args.getString(PageArgs.BOOK).orEmpty())
    emitAll(query.map { search(repo.strings, novel, it.trim()) })
  }

  private suspend fun search(context: Context, novel: Novel, query: String): List<Row> = buildList {
    if (query.isBlank()) {
      return@buildList
    }
    for ((chapter, part) in novel.chapters.withIndex()) {
      currentCoroutineContext().ensureActive()
      if (this@SearchPresenter.query.value.trim() != query) {
        return@buildList
      }
      val text = novel.read(chapter).text
      var index = text.indexOf(query, ignoreCase = true)
      while (0 <= index) {
        add(Row(LocationRowKeys.jump(chapter, index), part.title, text.substring(maxOf(0, index - 18), minOf(text.length, index + query.length + 36))))
        if (500 == size) {
          add(Row(LocationRowKeys.SEARCH_LIMIT, context.getString(R.string.search_limit)))
          return@buildList
        }
        index = text.indexOf(query, index + query.length, true)
      }
    }
  }
}
