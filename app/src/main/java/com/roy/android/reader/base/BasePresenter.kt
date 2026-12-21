package com.roy.android.reader.base

import android.os.Bundle
import androidx.annotation.MainThread
import com.roy.android.reader.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Work belongs to a stack entry. UI subscriptions belong to just one visible instance. */
@MainThread
abstract class BasePresenter<IV : IBaseView> : AutoCloseable {
  protected lateinit var repo: Repository
    private set
  protected lateinit var args: Bundle
    private set
  protected var iv: IV? = null
    private set

  private val lifetime = SupervisorJob()
  protected val scope = CoroutineScope(lifetime + Dispatchers.Main.immediate)
  private var attachment: CoroutineScope? = null
  internal val isAttached get() = null != iv
  internal val isClosed get() = !lifetime.isActive

  internal fun initialize(repository: Repository, arguments: Bundle) {
    check(!::repo.isInitialized)
    repo = repository
    args = arguments
  }

  internal fun attach(target: IV) {
    check(!isClosed && !isAttached)
    iv = target
    attachment = CoroutineScope(scope.coroutineContext + SupervisorJob(lifetime))
    onAttach(target)
  }

  internal fun detach() {
    if (!isAttached) {
      return
    }
    iv = null
    attachment?.cancel()
    attachment = null
    onDetach()
  }

  protected fun observe(block: suspend CoroutineScope.() -> Unit): Job = checkNotNull(attachment).launch(block = block)

  protected open fun onAttach(iv: IV) {}
  protected open fun onDetach() {}
  protected open fun onDestroy() {}

  final override fun close() {
    if (isClosed) {
      return
    }
    detach()
    lifetime.cancel()
    onDestroy()
  }
}
