package com.roy.android.reader.modules.transfer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.scanner.ScannerActivity
import kotlinx.coroutines.launch

class TransferActivity : RowsActivity<TransferPresenter>() {
  override fun createPresenter() = TransferPresenter()
  override val heading = R.string.wifi_title
  private var ownsSecureFlag = false

  override fun createAdapter(): RowAdapter = TransferAdapter(viewLifecycleOwner.lifecycleScope, ::select) {
    (presenter.directStatus.value as? DirectStatus.Waiting)?.qr
  }

  private val network by activityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
    presenter.networkPermission(result.isNotEmpty() && result.values.all { it })
    if (isResumed) {
      presenter.startIfGranted()
    }
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    // Removed QR codes should never linger in a fading RecyclerView holder.
    panel.list.itemAnimator = null
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        try {
          presenter.directStatus.collect { state ->
            panel.list.keepScreenOn = state.busy
            protectInvitation(state is DirectStatus.Waiting)
          }
        } finally {
          panel.list.keepScreenOn = false
          protectInvitation(false)
        }
      }
    }
  }

  private fun protectInvitation(protect: Boolean) {
    val flag = WindowManager.LayoutParams.FLAG_SECURE
    if (protect && 0 == (window.attributes.flags and flag)) {
      window.addFlags(flag)
      ownsSecureFlag = true
    } else if (!protect && ownsSecureFlag) {
      window.clearFlags(flag)
      ownsSecureFlag = false
    }
  }

  override fun onResume() {
    super.onResume()
    presenter.startIfGranted()
  }

  private fun start(request: TransferRequest) {
    if (!presenter.prepare(request)) {
      return
    }
    val permissions = transferPermissions(request, Build.VERSION.SDK_INT)
    if (permissions.any { PackageManager.PERMISSION_GRANTED != ContextCompat.checkSelfPermission(host, it) }) {
      network.launch(permissions.toTypedArray())
    } else {
      presenter.let {
        it.networkPermission(true)
        it.startIfGranted()
      }
    }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      TransferRowKeys.SCAN    -> if (presenter.canScan) {
        presentActivity(ScannerActivity())
      }
      TransferRowKeys.TOGGLE  -> if (presenter.running) {
        presenter.stop()
      } else {
        start(TransferRequest.Browser)
      }
      TransferRowKeys.SEND    -> if (presenter.canStart) {
        if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
          presentActivity(SendBookActivity())
        } else {
          repo.notice(getString(R.string.direct_sender_unsupported))
        }
      }
      TransferRowKeys.RECEIVE -> if (presenter.canStart) {
        presentActivity(ScannerActivity(direct = true))
      }
      TransferRowKeys.CANCEL  -> presenter.stop()
    }
  }

  override fun onPageResult(result: Any) {
    val data = result as? Bundle ?: return
    val book = data.getString(PageArgs.BOOK)
    if (null != book) {
      start(TransferRequest.Send(book))
    } else {
      val code = data.getString(ScannerActivity.EXTRA_INVITATION) ?: return
      val invitation = DirectInvitation.parse(code) ?: return
      start(TransferRequest.Receive(invitation))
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

internal fun transferPermissions(request: TransferRequest, sdk: Int): List<String> = buildList {
  if (37 <= sdk) {
    add(Manifest.permission.ACCESS_LOCAL_NETWORK)
  }
  if (TransferRequest.Browser != request) {
    if (Build.VERSION_CODES.TIRAMISU <= sdk) {
      add(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
      // Android 12 requires both permissions in the same request for precise access.
      add(Manifest.permission.ACCESS_COARSE_LOCATION)
      add(Manifest.permission.ACCESS_FINE_LOCATION)
    }
  }
}
