package com.roy.android.reader.modules.main

import android.net.Uri
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.importing.ImportRowKeys
import com.roy.android.reader.modules.library.BookListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.ShelfRowKeys
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.modules.library.withShelfOrder
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.modules.statistics.today
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

internal data class DrawerStats(val minutes: Long = 0, val books: Int = 0, val archived: Int = 0)

class MainPresenter : BookListPresenter() {
  override val supportsDrag = true

  val canDrag get() = searchText.isBlank() && selectedIds.isEmpty()

  fun importBooks(files: List<Uri>, tree: Uri? = null, openAfter: Boolean = false) {
    repo.importFiles(files, tree, openAfter)
  }

  internal fun drawerStats() = combine(repo.books, repo.days) { books, days ->
    val date = today()
    val seconds = days.firstOrNull { date == it.day }?.seconds ?: 0L
    val archived = books.count { it.archived }
    DrawerStats(seconds / 60, books.size - archived, archived)
  }.distinctUntilChanged()

  fun networkWarning() = repo.notice(repo.strings.getString(R.string.network_warning))

  suspend fun observeRequests(open: (String) -> Boolean) {
    // The container must finish restoring every page before the first external navigation.
    yield()
    repo.pendingOpen.collect { id ->
      if (null != id && open(id)) {
        repo.pendingOpen.compareAndSet(id, null)
      }
    }
  }

  // The launcher delivers an external request once, even if the window rotates during startup.
  internal fun resumeBook(id: String) {
    scope.launch {
      repo.ready.first { it }
      if (null != repo.db.find(id)) {
        repo.pendingOpen.value = id
      }
    }
  }

  internal fun saveShelfOrder(ids: List<String>) {
    if (1 < ids.size && canDrag) {
      repo.configure(repo.options.value.withShelfOrder(ids))
    }
  }

  override fun header(repo: Repository, books: List<Book>, options: Options): List<Row> = buildList {
    val context = repo.strings
    val recent = books.firstOrNull { 0 < it.updated }
    if (null == recent) {
      val title = if (books.isEmpty()) { R.string.first_book } else { R.string.between_pages }
      add(Row(ShelfRowKeys.HERO, context.getString(title), icon = context.getString(R.string.local_label)))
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
      add(Row(ShelfRowKeys.HERO, recent.title, subtitle, context.getString(R.string.widget_title), recent, recent.coverColor(context)))
    }
    add(Row(ShelfRowKeys.QUICK))
    val sort = settings.getValue(PreferenceKeys.SORT).display(context, options.setting(PreferenceKeys.SORT))
    add(Row(PreferenceKeys.SORT, context.getString(R.string.all_count, books.size), sort))
    if (books.isEmpty()) {
      add(Row(ImportRowKeys.FILES, context.getString(R.string.local_files), context.getString(R.string.share_tip), context.getString(R.string.icon_upload)))
      add(Row(ImportRowKeys.FOLDER, context.getString(R.string.from_folder), context.getString(R.string.auto_nested), context.getString(R.string.icon_folder)))
    }
  }
}
