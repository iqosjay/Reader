package com.roy.android.reader.modules.transfer

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import kotlinx.coroutines.flow.combine

class TransferPresenter : ListPresenter() {
  private var pendingStart = false
  private val address get() = repo.transfer.status.value
  val running get() = address.isNotEmpty()
  val canScan get() = address.startsWith(TRANSFER_URL_PREFIX)

  fun networkPermission(granted: Boolean) {
    // The result may be delivered at STARTED, before the page owns the window.
    pendingStart = granted
    if (!granted) {
      repo.notice(repo.strings.getString(R.string.network_denied))
    }
  }

  fun startIfGranted() {
    if (pendingStart) {
      start()
    }
  }

  fun start() {
    pendingStart = false
    repo.transfer.start()
  }

  fun stop() {
    pendingStart = false
    repo.transfer.stop()
  }

  override fun onDestroy() {
    // Removing the stack entry may happen while a scanner is covering this page.
    if (running) {
      stop()
    }
  }

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.transfer.status, repo.transfer.paired) { address, paired ->
      transferRows(repo.strings, address, paired)
    }
}
