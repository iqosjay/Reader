package com.roy.android.reader.modules.scanner

import android.net.Uri
import androidx.annotation.AnyThread
import androidx.annotation.StringRes
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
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
    fun closeScanner()
  }
}

class ScannerPresenter : BasePresenter<ScannerContract.IView>() {
  private var asked = false
  private var messageId = R.string.scanner_message_ready
  private val codes = Channel<List<String>>(Channel.CONFLATED)
  private val messages = Channel<Int>(Channel.CONFLATED)
  @Volatile private var scanning = false
  @Volatile private var galleryActive = false
    set(value) {
      field = value
      iv?.setGalleryEnabled(!value)
    }
  val transferRunning get() = repo.transfer.status.value.isNotEmpty()

  override fun onAttach(iv: ScannerContract.IView) {
    iv.showHint(messageId)
    iv.setGalleryEnabled(!galleryActive)
  }

  // Only the resumed page may approve a transfer. Gallery results wait through recreation.
  suspend fun scanWhileResumed() = coroutineScope {
    launch {
      repo.transfer.status.first { it.isEmpty() }
      iv?.closeScanner()
    }
    launch {
      for (message in messages) {
        iv?.showFeedback(message)
      }
    }
    scanning = true
    try {
      for (result in codes) {
        if (result.any(repo.transfer::approve)) {
          iv?.closeScanner()
          break
        }
        showMessage(R.string.scanner_message_invalid_code)
      }
    } finally {
      scanning = false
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
    if (!galleryActive) {
      repo.transfer.stop()
    }
  }

  fun showMessage(@StringRes id: Int) {
    messageId = id
    iv?.showHint(id)
  }

  fun cameraStateChanged(error: Boolean) {
    if (error) {
      showMessage(R.string.scanner_message_camera_unavailable)
    } else if (R.string.scanner_message_camera_unavailable == messageId) {
      showMessage(R.string.scanner_message_ready)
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
