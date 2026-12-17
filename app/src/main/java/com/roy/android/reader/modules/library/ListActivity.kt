package com.roy.android.reader.modules.library

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.databinding.ViewDataBinding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ActivityLibraryBinding
import com.roy.android.reader.modules.ReaderActivity
import com.roy.android.reader.modules.paint
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

abstract class ListActivity<VM : ListViewModel, Binding : ViewDataBinding> : ReaderActivity<VM, Binding>() {
  protected class EmptyState(
    @StringRes val text: Int,
    @DrawableRes val icon: Int = CommonR.drawable.ic_common_empty_list,
    @StringRes val hint: Int = 0
  )

  protected open val emptyState = EmptyState(R.string.empty)
  protected abstract val panel: ActivityLibraryBinding
  @get:StringRes protected abstract val heading: Int
  protected open val home = false
  protected open val searchHint = 0
  protected open val initiallySearching = false
  protected val args: Bundle by lazy { intent.extras ?: Bundle.EMPTY }
  protected val bookId get() = args.getString("book").orEmpty()
  protected open val pageTitle get() = getString(heading)
  protected lateinit var adapter: RowAdapter
    private set
  private var action: Job? = null
  private val backSearch = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      panel.bar.handleBack()
    }
  }

  protected open fun createAdapter() = RowAdapter(lifecycleScope, ::select)
  protected open fun firstItem(rows: List<Row>) = 0
  protected open suspend fun perform(row: Row, long: Boolean) {}
  protected open fun onRows(rows: List<Row>) {}

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val manager = LinearLayoutManager(this)
    adapter = createAdapter()
    adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    panel.let { views ->
      views.lifecycleOwner = this
      views.vm = viewModel
      viewModel.title.value = pageTitle
      views.list.let {
        it.layoutManager = manager
        it.adapter = adapter
      }
      views.cancel.setClickAction { repo.cancel() }
      if (!home) {
        views.bar.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { onBackPressedDispatcher.onBackPressed() }
      }
      if (0 != searchHint) {
        onBackPressedDispatcher.addCallback(this, backSearch)
        views.bar.let { bar ->
          bar.inflateMenu(if (home) R.menu.shelf else R.menu.search)
          bar.enableSearch(R.id.search, getString(searchHint), getString(R.string.clear_search), getString(R.string.close_search))
          bar.onSearchChanged = { text ->
            if (text != viewModel.query.value) {
              viewModel.query.value = text
              manager.scrollToPositionWithOffset(0, 0)
            }
          }
          bar.onSearchMode = { backSearch.isEnabled = it }
          if (savedInstanceState?.getBoolean("search") ?: initiallySearching) {
            val text = savedInstanceState?.getString("query") ?: viewModel.query.value
            viewModel.query.value = text
            bar.restoreSearch(text, null == savedInstanceState)
          } else {
            viewModel.query.value = ""
          }
        }
      }
    }

    var initial = null == savedInstanceState
    visible {
      launch {
        repo.task.collect { task ->
          panel.job.isVisible = null != task
          if (null != task) {
            panel.status.text = task.message
            panel.progress.let {
              it.isIndeterminate = 0 > task.percent
              it.progress = task.percent.coerceIn(0, 100)
            }
          }
        }
      }
      repo.ready.first { it }
      var failed = false
      viewModel.rows(repo, args).flowOn(Dispatchers.IO).catch { x ->
        failed = true
        repo.notice(repo.errorText(x, R.string.load_failed))
        emit(emptyList())
      }.collect { rows ->
        if (rows.isEmpty()) {
          val state = when {
            failed                             -> EmptyState(R.string.load_failed, 0)
            viewModel.query.value.isNotBlank() -> EmptyState(R.string.no_matches, CommonR.drawable.ic_bar_search)
            else                               -> emptyState
          }
          panel.list.let {
            it.emptyText = getText(state.text)
            it.emptyIcon = state.icon
            it.emptyHint = if (0 == state.hint) "" else getText(state.hint)
          }
        }
        adapter.render(rows, repo.options.value.palette(this@ListActivity))
        // An unpopulated adapter is not an empty result until the first query completes.
        panel.list.isEmptyViewEnabled = true
        if (initial && rows.isNotEmpty()) {
          val first = firstItem(rows)
          if (0 < first) {
            manager.scrollToPositionWithOffset(first.coerceIn(rows.indices), 0)
          }
          initial = false
        }
        if (!failed) {
          onRows(rows)
        }
      }
    }
  }

  override fun onPalette(colors: Palette) {
    panel.bar.paint(colors)
    panel.list.let {
      it.setBackgroundColor(colors.background)
      it.setEmptyColors(colors.text, colors.muted)
      if (colors.eink) {
        it.itemAnimator = null
      }
    }
    adapter.recolor(colors)
  }

  protected fun select(row: Row, long: Boolean) {
    if (isFinishing || Lifecycle.State.RESUMED != lifecycle.currentState || (action?.isActive ?: false)) {
      return
    }
    action = lifecycleScope.launch {
      try {
        perform(row, long)
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        repo.notice(repo.errorText(x, R.string.operation_failed))
      }
    }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.putBoolean("search", panel.bar.searchOpen)
    if (panel.bar.searchOpen) {
      outState.putString("query", viewModel.query.value.take(1024))
    }
    super.onSaveInstanceState(outState)
  }

  override fun onDestroy() {
    panel.list.adapter = null
    super.onDestroy()
  }
}

abstract class RowsActivity<VM : ListViewModel> : ListActivity<VM, ActivityLibraryBinding>() {
  final override val layout = R.layout.activity_library
  final override val panel get() = binding
}
