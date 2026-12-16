package com.roy.android.reader.modules.reading

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class ContentsViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    val content = repo.novel(args.getString("book").orEmpty())
    emitAll(query.map { text ->
      val needle = text.trim()
      content.chapters.mapIndexedNotNull { index, chapter ->
        if (chapter.title.contains(needle, true)) {
          Row("jump:$index:0", chapter.title, selected = index == args.getInt("chapter"))
        } else {
          null
        }
      }
    })
  }
}
