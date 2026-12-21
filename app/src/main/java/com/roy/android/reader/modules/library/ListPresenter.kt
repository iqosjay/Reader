package com.roy.android.reader.modules.library

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.data.Repository
import com.roy.android.reader.data.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

interface ListContract {
  interface IView : IBaseView {
    fun showTask(task: Task?)
    fun showRows(rows: List<Row>, failed: Boolean)
  }
}

abstract class ListPresenter : BasePresenter<ListContract.IView>() {
  protected val query = MutableStateFlow("")
  val searchText get() = query.value

  abstract fun rows(repo: Repository, args: Bundle): Flow<List<Row>>

  override fun onAttach(iv: ListContract.IView) {
    super.onAttach(iv)
    observe {
      repo.task.collect { task -> this@ListPresenter.iv?.showTask(task) }
    }
    observe {
      repo.ready.first { it }
      var failed = false
      rows(repo, args).flowOn(Dispatchers.IO).catch { x ->
        failed = true
        repo.notice(repo.errorText(x, R.string.load_failed))
        emit(emptyList())
      }.collect { rows -> this@ListPresenter.iv?.showRows(rows, failed) }
    }
  }

  fun changeQuery(value: String) {
    query.value = value
  }

  fun cancelTask() = repo.cancel()

  fun reportFailure(x: Throwable) = repo.notice(repo.errorText(x, R.string.operation_failed))
}
