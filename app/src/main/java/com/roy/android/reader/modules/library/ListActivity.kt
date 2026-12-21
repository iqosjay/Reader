package com.roy.android.reader.modules.library

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.data.Task
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.roy.android.reader.common.R as CommonR

abstract class ListActivity<P : ListPresenter>(args: Bundle = Bundle.EMPTY) : BaseActivity<ListContract.IView, P>(args), ListContract.IView {
  protected class EmptyState(
    @param:StringRes val text: Int,
    @param:DrawableRes val icon: Int = CommonR.drawable.ic_common_empty_list,
    @param:StringRes val hint: Int = 0
  )

  protected open val emptyState = EmptyState(R.string.empty)
  protected lateinit var panel: ListContentView
    private set
  private lateinit var manager: LinearLayoutManager
  private var initial = false
  @get:StringRes protected abstract val heading: Int
  protected open val searchHint = 0
  protected open val initiallySearching = false
  protected open val pageTitle get() = getString(heading)
  protected lateinit var adapter: RowAdapter
    private set
  private var action: Job? = null
  private val cancelTask = View.OnClickListener { presenter.cancelTask() }
  private val backSearch = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      actionbar.handleBack()
    }
  }

  protected open fun createAdapter() = RowAdapter(viewLifecycleOwner.lifecycleScope, ::select)
  protected open fun firstItem(rows: List<Row>) = 0
  protected open suspend fun perform(row: Row, long: Boolean) {}
  protected open fun onRows(rows: List<Row>) {}

  override fun onCreate() {
    super.onCreate()
    panel = ListContentView(context)
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    initial = null == savedInstanceState
    manager = LinearLayoutManager(context)
    adapter = createAdapter()
    adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    useActionbar(panel.barSlot, pageTitle)
    panel.let { views ->
      views.list.let {
        it.layoutManager = manager
        it.adapter = adapter
      }
      views.cancel.setClickAction(cancelTask)
    }
    if (0 != searchHint) {
      onBackPressedDispatcher.addCallback(viewLifecycleOwner, backSearch)
      actionbar.let { bar ->
        bar.enableSearch(R.id.search, getString(R.string.search), getString(searchHint), getString(R.string.clear_search), getString(R.string.close_search))
        bar.onSearchChanged = { text ->
          if (text != presenter.searchText) {
            presenter.changeQuery(text)
            manager.scrollToPositionWithOffset(0, 0)
          }
        }
        bar.onSearchMode = { searching ->
          backSearch.isEnabled = searching
          onSearchModeChanged(searching)
        }
        if (savedInstanceState?.getBoolean(STATE_SEARCH_OPEN) ?: initiallySearching) {
          val text = savedInstanceState?.getString(STATE_QUERY) ?: presenter.searchText
          presenter.changeQuery(text)
          bar.restoreSearch(text, null == savedInstanceState)
        } else {
          presenter.changeQuery("")
        }
      }
    }
  }

  protected open fun onSearchModeChanged(open: Boolean) {}

  override fun showTask(task: Task?) {
    panel.let { views ->
      if (null != task && task.importing) {
        views.job.isVisible = false
        val loadingView = views.loadingView?.takeIf { it.isVisible } ?: views.startLoading(repo.options.value.palette(context), cancelTask)
        loadingView.render(task)
        return
      }
      views.stopLoading()
      views.job.isVisible = null != task
      if (null != task) {
        views.status.text = task.message
        views.progress.let {
          it.isIndeterminate = 0 > task.percent
          it.progress = task.percent.coerceIn(0, 100)
        }
      }
    }
  }

  final override fun showRows(rows: List<Row>, failed: Boolean) {
    if (rows.isEmpty()) {
      val state = when {
        failed                            -> EmptyState(R.string.load_failed, 0)
        presenter.searchText.isNotBlank() -> EmptyState(R.string.no_matches, CommonR.drawable.ic_bar_search)
        else                              -> emptyState
      }
      panel.list.let {
        it.emptyText = getText(state.text)
        it.emptyIcon = state.icon
        it.emptyHint = if (0 == state.hint) { "" } else { getText(state.hint) }
      }
    }
    adapter.render(rows, repo.options.value.palette(context))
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

  override fun onPalette(colors: Palette) {
    panel.let { views ->
      views.loadingView?.takeIf { it.isVisible }?.paint(colors)
      views.list.let {
        it.setBackgroundColor(colors.background)
        it.setEmptyColors(colors.text, colors.muted)
        if (colors.eink) {
          it.itemAnimator = null
        }
      }
    }
    adapter.recolor(colors)
  }

  protected fun select(row: Row, long: Boolean) {
    if (isFinishing || Lifecycle.State.RESUMED != lifecycle.currentState || (action?.isActive ?: false)) {
      return
    }
    action = viewLifecycleOwner.lifecycleScope.launch {
      try {
        perform(row, long)
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        presenter.reportFailure(x)
      }
    }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.putBoolean(STATE_SEARCH_OPEN, actionbar.searchOpen)
    if (actionbar.searchOpen) {
      outState.putString(STATE_QUERY, presenter.searchText.take(1024))
    }
    super.onSaveInstanceState(outState)
  }

  override fun onViewDestroyed() {
    panel.let { views ->
      views.stopLoading()
      views.list.adapter = null
    }
    super.onViewDestroyed()
  }

  private companion object {
    const val STATE_SEARCH_OPEN = "search"
    const val STATE_QUERY = "query"
  }
}

abstract class RowsActivity<P : ListPresenter>(args: Bundle = Bundle.EMPTY) : ListActivity<P>(args) {
  final override fun onCreate() {
    super.onCreate()
    setContentView(panel)
  }
}
