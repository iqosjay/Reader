package com.roy.android.reader.modules.library

import android.app.ActivityOptions
import android.app.SharedElementCallback
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.databinding.ViewDataBinding
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.databinding.ActivityLibraryBinding
import com.roy.android.reader.modules.detail.BookDetailActivity
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose
import com.roy.android.reader.widgets.BookCover

abstract class BookListActivity<VM : BookListViewModel, Binding : ViewDataBinding> : ListActivity<VM, Binding>() {
  final override val searchHint = R.string.find_books
  private val cancelSelection = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      viewModel.selection.value = emptySet()
    }
  }

  override fun createAdapter() = BookListAdapter(lifecycleScope, ::select)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    onBackPressedDispatcher.addCallback(this, cancelSelection)
    visible {
      viewModel.selection.collect { ids ->
        cancelSelection.isEnabled = ids.isNotEmpty()
        viewModel.title.value = if (ids.isEmpty()) pageTitle else getString(R.string.selection_count, ids.size)
      }
    }
    setExitSharedElementCallback(object : SharedElementCallback() {
      override fun onMapSharedElements(names: MutableList<String>, sharedElements: MutableMap<String, View>) {
        for (name in names) {
          val cover = sharedElements[name] as? BookCover
          if (null == cover || !cover.isShown || name != cover.transitionName || !cover.isAttachedToWindow) {
            sharedElements.remove(name)
          }
        }
      }
    })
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
    val target = Intent(this, BookDetailActivity::class.java).putExtra("book", id)
    val cover = (adapter as BookListAdapter).visibleCover(panel.list, id)
    if (null == cover || repo.options.value.flag("eink")) {
      startActivity(target)
      return
    }
    val transition = ActivityOptions.makeSceneTransitionAnimation(this, cover, BookCover.nameFor(id))
    startActivity(target.putExtra("shared", true), transition.toBundle())
  }

  private suspend fun batch(ids: List<String>) {
    if (ids.isEmpty()) {
      return
    }
    val archive = if (viewModel.archived) R.string.unarchive else R.string.archive
    val choices = listOf(getString(R.string.change_group), getString(archive), getString(R.string.delete_copy))
    when (choose(this, getString(R.string.batch), choices)) {
      0    -> changeGroup(ids, "")
      1    -> archiveBooks(ids, !viewModel.archived)
      2    -> deleteBooks(ids)
      else -> return
    }
    viewModel.selection.value = emptySet()
  }
}

abstract class CollectionActivity<VM : BookListViewModel> : BookListActivity<VM, ActivityLibraryBinding>() {
  final override val layout = R.layout.activity_library
  final override val panel get() = binding
}
