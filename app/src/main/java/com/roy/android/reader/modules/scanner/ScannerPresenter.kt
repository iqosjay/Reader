package com.roy.android.reader.modules.scanner

import android.net.Uri
import androidx.annotation.AnyThread
import androidx.annotation.StringRes
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.modules.transfer.DirectInvitation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface ScannerContract {
  interface IView : IBaseView {
    fun showHint(@StringRes message: Int)
    fun showFeedback(@StringRes message: Int)
    fun setGalleryEnabled(enabled: Boolean)
    fun closeScanner(invitation: String? = null)
  }
}

class ScannerPresenter : BasePresenter<ScannerContract.IView>() {
  private val direct get() = args.getBoolean(ScannerActivity.EXTRA_DIRECT)
  private val readyMessage get() = if (direct) { R.string.direct_scan_hint } else { R.string.scanner_message_ready }
  private var asked = false
  private var messageId: Int? = null
  private var completed = false
  private val codes = Channel<List<String>>(Channel.CONFLATED)
  private val messages = Channel<Int>(Channel.CONFLATED)
  @Volatile private var scanning = false
  @Volatile private var galleryActive = false
    set(value) {
      field = value
      iv?.setGalleryEnabled(!value)
    }
  val canScan get() = direct || repo.transfer.status.value.isNotEmpty()

  override fun onAttach(iv: ScannerContract.IView) {
    iv.let {
      it.showHint(messageId ?: readyMessage)
      it.setGalleryEnabled(!galleryActive)
    }
  }

  // Only the resumed page may approve a transfer. Gallery results wait through recreation.
  suspend fun scanWhileResumed() = coroutineScope {
    if (completed) {
      return@coroutineScope
    }
    val browser = if (direct) {
      null
    } else {
      launch {
        repo.transfer.status.first { it.isEmpty() }
        complete()
      }
    }
    val feedback = launch {
      for (message in messages) {
        iv?.showFeedback(message)
      }
    }
    scanning = true
    try {
      for (result in codes) {
        if (direct) {
          val invitation = result.firstOrNull { null != DirectInvitation.parse(it) }
          if (null != invitation) {
            complete(invitation)
            break
          }
          showMessage(R.string.direct_invalid_code)
        } else if (result.any(repo.transfer::approve)) {
          complete()
          break
        } else {
          showMessage(R.string.scanner_message_invalid_code)
        }
      }
    } finally {
      scanning = false
      browser?.cancel()
      feedback.cancel()
    }
  }

  private fun complete(invitation: String? = null) {
    val view = iv ?: return
    if (!completed) {
      completed = true
      view.closeScanner(invitation)
    }
  }

  fun requestPermissionOnce(): Boolean {
    if (asked) {
      return false
    }
    asked = true
    return true
  }

  fun onBackground() {
    if (!direct && !galleryActive) {
      repo.transfer.stop()
    }
  }

  fun showReady() {
    showMessage(readyMessage)
  }

  fun showMessage(@StringRes id: Int) {
    messageId = id
    iv?.showHint(id)
  }

  fun cameraStateChanged(error: Boolean) {
    if (error) {
      showMessage(R.string.scanner_message_camera_unavailable)
    } else if (R.string.scanner_message_camera_unavailable == messageId) {
      showReady()
    }
  }

  @AnyThread
  fun onQRDecoded(value: String) {
    if (scanning && !galleryActive) {
      codes.trySend(listOf(value))
    }
  }

  fun beginGallery(): Boolean {
    if (galleryActive) {
      return false
    }
    galleryActive = true
    return true
  }

  fun gallery(uri: Uri?) {
    if (null == uri) {
      galleryActive = false
      return
    }
    galleryActive = true
    val resolver = repo.app.contentResolver
    scope.launch {
      try {
        val result = withContext(Dispatchers.IO) { QRCodeImageDecoder.decode(resolver, uri) }
        if (result.isEmpty()) {
          messages.trySend(R.string.scanner_gallery_no_code)
        } else {
          codes.trySend(result)
        }
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        messages.trySend(R.string.scanner_gallery_read_error)
      } finally {
        galleryActive = false
      }
    }
  }

  override fun onDestroy() {
    codes.cancel()
    messages.cancel()
  }
}
