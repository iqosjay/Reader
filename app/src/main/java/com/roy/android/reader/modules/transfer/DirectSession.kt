package com.roy.android.reader.modules.transfer

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.format.Formatter
import androidx.annotation.StringRes
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.roy.android.reader.R
import com.roy.android.reader.common.transfer.DirectTransfer
import com.roy.android.reader.data.BookFiles
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.parser.NovelFormat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed class DirectStatus(val busy: Boolean) {
  data object Idle : DirectStatus(false)
  data object Starting : DirectStatus(true)
  data object Connecting : DirectStatus(true)
  class Waiting(val title: String, val size: String, val qr: Bitmap) : DirectStatus(true)
  class Moving(val sending: Boolean, val name: String, val percent: Int) : DirectStatus(true)
  class Importing(val name: String) : DirectStatus(true)
  class Result(@param:StringRes val message: Int, val detail: String = "") : DirectStatus(false)
}

internal sealed interface TransferRequest {
  data object Browser : TransferRequest
  class Send(val bookId: String) : TransferRequest
  class Receive(val invitation: DirectInvitation) : TransferRequest
}

internal class DirectSession(private val repo: Repository, private val scope: CoroutineScope) {
  val state = MutableStateFlow<DirectStatus>(DirectStatus.Idle)
  private var task: Job? = null

  fun stop() {
    task?.cancel()
    state.value = DirectStatus.Idle
  }

  fun start(request: TransferRequest) {
    if (state.value.busy || TransferRequest.Browser == request) {
      return
    }
    val previousTask = task
    state.value = if (request is TransferRequest.Send) { DirectStatus.Starting } else { DirectStatus.Connecting }
    task = scope.launch(Dispatchers.IO) {
      // Wait for the prior reservation and network callback to be released before retrying.
      previousTask?.join()
      val report: (DirectStatus) -> Unit = { next ->
        // A cancelled transfer may still have one JNI callback in flight.
        state.update { previous -> if (isActive) { next } else { previous } }
      }
      try {
        repo.ready.first { it }
        val result = when (request) {
          is TransferRequest.Send    -> send(request.bookId, report)
          is TransferRequest.Receive -> receive(request.invitation, report)
          TransferRequest.Browser    -> return@launch
        }
        report(result)
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        val failure = when (state.value) {
          DirectStatus.Starting     -> DirectStatus.Result(R.string.direct_hotspot_failed)
          DirectStatus.Connecting   -> DirectStatus.Result(R.string.direct_join_failed)
          is DirectStatus.Importing -> DirectStatus.Result(R.string.direct_import_failed, repo.errorText(x, R.string.read_failed))
          else                      -> DirectStatus.Result(R.string.direct_failed)
        }
        report(failure)
      }
    }
  }

  private suspend fun send(bookId: String, report: (DirectStatus) -> Unit): DirectStatus.Result {
    if (Build.VERSION_CODES.O > Build.VERSION.SDK_INT) {
      return DirectStatus.Result(R.string.direct_sender_unsupported)
    }
    val book = repo.db.find(bookId)?.takeUnless { it.archived } ?: return DirectStatus.Result(R.string.direct_missing)
    val source = File(repo.directory(book.id), BookFiles.SOURCE)
    val secret = DirectInvitation.newSecret()
    return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
      val size = descriptor.statSize
      if (size !in 1L..DirectTransfer.MAX_SIZE) {
        return@use DirectStatus.Result(R.string.direct_size_limit)
      }
      SenderHotspot(repo.app).use { wifi ->
        val hotspot = wifi.start()
        currentCoroutineContext().ensureActive()
        // Local-only hotspots do not have a client Network handle. Bind only to the AP's IPv4 address.
        val transfer = DirectTransfer(
          0L, hotspot.address, "", 0, descriptor.fd, size, book.transferName(), book.id, secret
        ) { bytes, _ ->
          report(DirectStatus.Moving(true, book.title, (bytes * 100 / size).toInt()))
        }
        transfer.use {
          if (0 >= it.port) {
            return DirectStatus.Result(R.string.wifi_start_failed)
          }
          val invitation = DirectInvitation(hotspot, it.port, size, book.id, secret)
          report(DirectStatus.Waiting(book.title, Formatter.formatFileSize(repo.strings, size), invitation.qrImage()))
          when (it.exchange(wifi::awaitLoss)) {
            DirectTransfer.DELIVERED -> DirectStatus.Result(R.string.direct_sent, book.title)
            DirectTransfer.EXPIRED   -> DirectStatus.Result(R.string.direct_expired)
            else                     -> DirectStatus.Result(R.string.direct_failed)
          }
        }
      }
    }
  }

  private suspend fun receive(invitation: DirectInvitation, report: (DirectStatus) -> Unit): DirectStatus.Result {
    val size = invitation.size
    val file = File.createTempFile(TEMP_PREFIX, BookFiles.TEMP_SUFFIX, repo.app.cacheDir)
    try {
      return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).use { descriptor ->
        // Keep only the open descriptor. Even process death cannot leave a partial download behind.
        check(file.delete())
        val name = ReceiverWifi(repo.app).use { wifi ->
          val hotspot = invitation.hotspot
          val endpoint = wifi.connect(hotspot.ssid, hotspot.password, hotspot.wpa3, invitation.address)
          currentCoroutineContext().ensureActive()
          if (endpoint.address == invitation.address) {
            return DirectStatus.Result(R.string.direct_same_phone)
          }
          val transfer = DirectTransfer(
            endpoint.network.networkHandle, endpoint.address, invitation.address, invitation.port, descriptor.fd,
            size, "", invitation.bookId, invitation.secret
          ) { bytes, filename ->
            report(DirectStatus.Moving(false, filename, (bytes * 100 / size).toInt()))
          }
          val result = transfer.use { it.exchange(wifi::awaitLoss) }
          if (DirectTransfer.DELIVERED != result || size != descriptor.statSize) {
            return DirectStatus.Result(R.string.direct_failed)
          }
          transfer.filename
        }
        currentCoroutineContext().ensureActive()
        report(DirectStatus.Importing(name))
        // Native uses pwrite, so the descriptor still points at the beginning of the book.
        val fresh = ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {
          repo.receive(it, name, invitation.bookId)
        }
        DirectStatus.Result(if (fresh) { R.string.imported } else { R.string.web_duplicate }, name)
      }
    } finally {
      if (file.exists()) {
        file.delete()
      }
    }
  }

  private suspend fun DirectTransfer.exchange(awaitLoss: suspend () -> Unit): Int = coroutineScope {
    // nativeRun waits on epoll. A second coroutine must wake it even when the presenter is cancelled.
    val watch = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
      try {
        awaitLoss()
      } finally {
        this@exchange.close()
      }
    }
    try {
      ensureActive()
      this@exchange.run()
    } finally {
      watch.cancel()
    }
  }

  private fun Book.transferName(): String {
    val suffix = if (NovelFormat.EPUB == encoding) { NovelFormat.EPUB_SUFFIX } else { NovelFormat.TXT_SUFFIX }
    val source = name.substringAfterLast('/').substringAfterLast('\\').trim()
    val safe = source.removeSuffixIgnoreCase(suffix).filterNot {
      it.isISOControl() || Character.FORMAT.toInt() == Character.getType(it)
    }.trim().take(240)
    return safe.ifBlank { id } + suffix
  }

  private fun String.removeSuffixIgnoreCase(suffix: String) = if (endsWith(suffix, true)) { dropLast(suffix.length) } else { this }

  private fun DirectInvitation.qrImage(): Bitmap {
    val matrix = QRCodeWriter().encode(encode(), BarcodeFormat.QR_CODE, 0, 0)
    val width = matrix.width
    val pixels = IntArray(width * matrix.height) { index ->
      if (matrix[index % width, index / width]) { Color.BLACK } else { Color.WHITE }
    }
    return Bitmap.createBitmap(pixels, width, matrix.height, Bitmap.Config.ARGB_8888)
  }

  private companion object {
    const val TEMP_PREFIX = "reader-phone-"
  }
}
