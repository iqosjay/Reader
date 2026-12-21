package com.roy.android.reader.modules.transfer

import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.scanner.ScannerActivity

class TransferActivity : RowsActivity<TransferViewModel>() {
  override val modelClass = TransferViewModel::class.java
  override val heading = R.string.wifi_title

  private val network by activityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (!granted) {
      repo.notice(getString(R.string.network_denied))
    } else if (!isFinishing && !isDestroyed) {
      // A permission result can arrive at STARTED, before the page becomes the active one.
      viewModel.pendingStart = true
      startIfReady()
    }
  }

  override fun onResume() {
    super.onResume()
    startIfReady()
  }

  private fun startIfReady() {
    if (isResumed && viewModel.pendingStart) {
      viewModel.pendingStart = false
      repo.transfer.start()
    }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      "scan"       -> if (repo.transfer.status.value.startsWith("http://")) {
        push(ScannerActivity::class.java)
      }
      "wifiToggle" -> when {
        repo.transfer.status.value.isNotEmpty() -> repo.transfer.stop()
        37 <= Build.VERSION.SDK_INT             -> network.launch("android.permission.ACCESS_LOCAL_NETWORK")
        else                                    -> repo.transfer.start()
      }
    }
  }

  override fun onStop() {
    // Opening the scanner stops this page while the shared window stays in the foreground.
    if (!host.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !host.isChangingConfigurations) {
      repo.transfer.stop()
    }
    super.onStop()
  }

  override fun onPageDestroyed() {
    // A pop to the shelf can remove both pages while this one is already stopped.
    if (!host.isChangingConfigurations && repo.transfer.status.value.isNotEmpty()) {
      repo.transfer.stop()
    }
    super.onPageDestroyed()
  }
}
