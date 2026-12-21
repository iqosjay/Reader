package com.roy.android.reader.modules.library

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.detail.BookDetailActivity
import com.roy.android.reader.util.choose

abstract class BookListActivity<P : BookListPresenter>(args: Bundle = Bundle.EMPTY) : ListActivity<P>(args), IBookListView {
  final override val searchHint = R.string.find_books
  private val cancelSelection = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      presenter.setSelection(emptySet())
    }
  }

  override fun createAdapter() = BookListAdapter(viewLifecycleOwner.lifecycleScope, ::select)

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    onBackPressedDispatcher.addCallback(viewLifecycleOwner, cancelSelection)
    savedInstanceState?.getStringArrayList(STATE_SELECTED)?.let { presenter.setSelection(it.toSet()) }
  }

  final override fun showSelection(count: Int) {
    cancelSelection.isEnabled = 0 < count
    actionbar.title = if (0 == count) { pageTitle } else { getString(R.string.selection_count, count) }
    onSelectionChanged(count)
  }

  protected open fun onSelectionChanged(count: Int) {}

  override fun onSaveInstanceState(outState: Bundle) {
    if (presenter.selectedIds.isNotEmpty()) {
      outState.putStringArrayList(STATE_SELECTED, ArrayList(presenter.selectedIds))
    }
    super.onSaveInstanceState(outState)
  }

  final override suspend fun perform(row: Row, long: Boolean) {
    val selected = presenter.selectedIds
    val book = row.book
    when {
      ShelfRowKeys.BATCH == row.key  -> batch(selected.toList())
      ShelfRowKeys.CANCEL == row.key -> presenter.setSelection(emptySet())
      null == book                   -> onShelfAction(row)
      ShelfRowKeys.HERO == row.key   -> onShelfAction(row)
      long || selected.isNotEmpty()  -> {
        presenter.toggle(book.id)
        if (selected.isEmpty()) {
          panel.list.scrollToPosition(0)
        }
      }
      else                           -> showDetails(book.id)
    }
  }

  protected open suspend fun onShelfAction(row: Row) {}

  private fun showDetails(id: String) {
    val key = if (repo.options.value.flag(PreferenceKeys.E_INK)) {
      null
    } else {
      (adapter as BookListAdapter).visibleCover(panel.list, id)?.transitionName
    }
    presentActivity(BookDetailActivity(id), sharedKey = key)
  }

  private suspend fun batch(ids: List<String>) {
    if (ids.isEmpty()) {
      return
    }
    val archive = if (presenter.archived) { R.string.unarchive } else { R.string.archive }
    val choices = listOf(getString(R.string.change_group), getString(archive), getString(R.string.delete_copy))
    when (host.choose(viewLifecycleOwner, getString(R.string.batch), choices)) {
      0    -> host.groupName("")?.let { presenter.changeGroup(ids, it) }
      1    -> presenter.archiveBooks(ids, !presenter.archived)
      2    -> if (host.confirmDeletion(ids.size)) {
        presenter.deleteBooks(ids)
      }
      else -> return
    }
    presenter.setSelection(emptySet())
  }

  private companion object {
    const val STATE_SELECTED = "selected"
  }
}

abstract class CollectionActivity<P : BookListPresenter>(args: Bundle = Bundle.EMPTY) : BookListActivity<P>(args) {
  final override fun onCreate() {
    super.onCreate()
    setContentView(panel)
  }
}
