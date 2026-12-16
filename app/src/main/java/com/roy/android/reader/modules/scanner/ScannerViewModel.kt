package com.roy.android.reader.modules.scanner

import android.content.ContentResolver
import android.content.res.Resources
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScannerViewModel : BaseViewModel() {
  val message = MutableStateFlow<String?>(null)
  var messageId = R.string.scanner_message_ready
    private set
  private var resources: Resources? = null
  var asked = false
  val galleryActive = MutableStateFlow(false)
  private val codes = Channel<List<String>>(Channel.CONFLATED)
  private val messages = Channel<Int>(Channel.CONFLATED)
  val results = codes.receiveAsFlow()
  val feedback = messages.receiveAsFlow()

  fun bindResources(value: Resources) {
    resources = value
    showMessage(messageId)
  }

  fun showMessage(@StringRes id: Int) {
    messageId = id
    message.value = resources?.getString(id)
  }

  fun onQRDecoded(value: String) {
    if (!galleryActive.value) {
      codes.trySend(listOf(value))
    }
  }

  fun gallery(resolver: ContentResolver, uri: Uri?) {
    if (null == uri) {
      galleryActive.value = false
      return
    }
    galleryActive.value = true
    viewModelScope.launch {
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
        galleryActive.value = false
      }
    }
  }
}
