package com.roy.android.reader.modules.transfer

import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.scanner.ScannerActivity

class TransferActivity : RowsActivity<TransferPresenter>() {
  override fun createPresenter() = TransferPresenter()
  override val heading = R.string.wifi_title

  private val network by activityResult(ActivityResultContracts.RequestPermission()) { granted ->
    presenter.networkPermission(granted)
    if (isResumed) {
      presenter.startIfGranted()
    }
  }

  override fun onResume() {
    super.onResume()
    presenter.startIfGranted()
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      TransferRowKeys.SCAN   -> if (presenter.canScan) {
        presentActivity(ScannerActivity())
      }
      TransferRowKeys.TOGGLE -> when {
        presenter.running           -> presenter.stop()
        37 <= Build.VERSION.SDK_INT -> network.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        else                        -> presenter.start()
      }
    }
  }

  override fun onStop() {
    // Opening the scanner stops this page while the shared window stays in the foreground.
    if (!host.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !host.isChangingConfigurations) {
      presenter.stop()
    }
    super.onStop()
  }
}
