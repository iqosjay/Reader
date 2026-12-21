package com.roy.android.reader.modules.transfer

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import kotlinx.coroutines.flow.combine

class TransferPresenter : ListPresenter() {
  private var pending: TransferRequest? = null
  private var granted = false
  private val direct by lazy(LazyThreadSafetyMode.NONE) { DirectSession(repo, scope) }
  private val address get() = repo.transfer.status.value
  val running get() = address.isNotEmpty()
  val canScan get() = address.startsWith(TRANSFER_URL_PREFIX)
  val canStart get() = !running && !directStatus.value.busy && null == pending
  internal val directStatus get() = direct.state

  internal fun prepare(request: TransferRequest): Boolean {
    if (!canStart) {
      return false
    }
    direct.stop()
    granted = false
    pending = request
    return true
  }

  fun networkPermission(granted: Boolean) {
    // A permission result can arrive at STARTED, before the page owns the window.
    this.granted = granted
    if (!granted) {
      val message = if (TransferRequest.Browser == pending) { R.string.network_denied } else { R.string.direct_permissions }
      pending = null
      repo.notice(repo.strings.getString(message))
    }
  }

  fun startIfGranted() {
    val request = pending ?: return
    if (!granted) {
      return
    }
    pending = null
    granted = false
    if (TransferRequest.Browser == request) {
      repo.transfer.start()
    } else {
      direct.start(request)
    }
  }

  fun stop() {
    if (running) {
      repo.transfer.stop()
    }
    if (directStatus.value.busy) {
      direct.stop()
    }
  }

  override fun onDestroy() {
    pending = null
    stop()
  }

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.transfer.status, repo.transfer.paired, directStatus) { address, paired, status ->
      transferRows(repo.strings, address, paired, status)
    }
}
