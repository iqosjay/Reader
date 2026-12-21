package com.roy.android.reader.modules.main

import androidx.lifecycle.viewModelScope
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.library.BookListViewModel
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.modules.library.withShelfOrder
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.settings.settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainViewModel : BookListViewModel() {
  override val supportsDrag = true

  // The launcher delivers an external request once, even if the window rotates during startup.
  internal fun resumeBook(repo: Repository, id: String) {
    viewModelScope.launch {
      repo.ready.first { it }
      if (null != repo.db.find(id)) {
        repo.pendingOpen.value = id
      }
    }
  }

  internal fun saveShelfOrder(repo: Repository, ids: List<String>) {
    if (1 < ids.size && query.value.isBlank() && selection.value.isEmpty()) {
      repo.configure(repo.options.value.withShelfOrder(ids))
    }
  }

  override fun header(repo: Repository, books: List<Book>, options: Options): List<Row> = buildList {
    val context = repo.strings
    val recent = books.firstOrNull { 0 < it.updated }
    if (null == recent) {
      val title = if (books.isEmpty()) R.string.first_book else R.string.between_pages
      add(Row("hero", context.getString(title), icon = context.getString(R.string.local_label)))
    } else {
      // The shelf must stay usable while a book is being reindexed.
      val chapter = try {
        repo.novel(recent.id).chapters.getOrNull(recent.chapter)?.title
      } catch (x: Throwable) {
        if (x is Error || x is CancellationException) {
          throw x
        }
        null
      }
      val subtitle = chapter?.takeIf { it.isNotBlank() } ?: context.getString(R.string.last_read, recent.progress)
      add(Row("hero", recent.title, subtitle, context.getString(R.string.widget_title), recent, recent.coverColor(context)))
    }
    add(Row("quick"))
    add(Row("sort", context.getString(R.string.all_count, books.size), settings.getValue("sort").display(context, options.setting("sort"))))
    if (books.isEmpty()) {
      add(Row("files", context.getString(R.string.local_files), context.getString(R.string.share_tip), context.getString(R.string.icon_upload)))
      add(Row("folder", context.getString(R.string.from_folder), context.getString(R.string.auto_nested), context.getString(R.string.icon_folder)))
    }
  }
}
