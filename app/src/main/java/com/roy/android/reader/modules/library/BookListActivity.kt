package com.roy.android.reader.modules.library

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.databinding.ViewDataBinding
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.databinding.ActivityLibraryBinding
import com.roy.android.reader.modules.detail.BookDetailActivity
import com.roy.android.reader.util.choose

abstract class BookListActivity<VM : BookListViewModel, Binding : ViewDataBinding> : ListActivity<VM, Binding>() {
  final override val searchHint = R.string.find_books
  private val cancelSelection = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      viewModel.selection.value = emptySet()
    }
  }

  override fun createAdapter() = BookListAdapter(viewLifecycleOwner.lifecycleScope, ::select)

  override fun onPageCreated(savedInstanceState: Bundle?) {
    super.onPageCreated(savedInstanceState)
    onBackPressedDispatcher.addCallback(viewLifecycleOwner, cancelSelection)
    visible {
      viewModel.selection.collect { ids ->
        cancelSelection.isEnabled = ids.isNotEmpty()
        viewModel.title.value = if (ids.isEmpty()) pageTitle else getString(R.string.selection_count, ids.size)
      }
    }
  }

  final override suspend fun perform(row: Row, long: Boolean) {
    val selected = viewModel.selection.value
    val book = row.book
    when {
      "batch" == row.key                -> batch(selected.toList())
      "cancel" == row.key               -> viewModel.selection.value = emptySet()
      null == book                      -> onShelfAction(row)
      "hero" == row.key                 -> onShelfAction(row)
      long || selected.isNotEmpty()     -> {
        viewModel.toggle(book.id)
        if (selected.isEmpty()) {
          panel.list.scrollToPosition(0)
        }
      }
      else                              -> showDetails(book.id)
    }
  }

  protected open suspend fun onShelfAction(row: Row) {}

  private fun showDetails(id: String) {
    val key = if (repo.options.value.flag("eink")) {
      null
    } else {
      (adapter as BookListAdapter).visibleCover(panel.list, id)?.transitionName
    }
    push(BookDetailActivity::class.java, bookArgs(id), sharedKey = key)
  }

  private suspend fun batch(ids: List<String>) {
    if (ids.isEmpty()) {
      return
    }
    val archive = if (viewModel.archived) R.string.unarchive else R.string.archive
    val choices = listOf(getString(R.string.change_group), getString(archive), getString(R.string.delete_copy))
    when (host.choose(viewLifecycleOwner, getString(R.string.batch), choices)) {
      0    -> host.changeGroup(ids, "")
      1    -> host.archiveBooks(ids, !viewModel.archived)
      2    -> host.deleteBooks(ids)
      else -> return
    }
    viewModel.selection.value = emptySet()
  }
}

abstract class CollectionActivity<VM : BookListViewModel> : BookListActivity<VM, ActivityLibraryBinding>() {
  final override val layoutId = R.layout.activity_library
  final override val panel get() = binding
}
