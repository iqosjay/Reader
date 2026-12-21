package com.roy.android.reader.modules.transfer

import android.net.ConnectivityManager
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import com.roy.android.reader.R
import com.roy.android.reader.common.transfer.TransferServer
import com.roy.android.reader.data.Repository
import java.net.URLDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val TRANSFER_URL_PREFIX = "http://"
private const val UPLOAD_PAGE = "upload.html"
private val uploadPlaceholder = Regex("""\{\{([a-z]+)\}\}""")

private object UploadKeys {
  const val LANGUAGE = "lang"
  const val APP = "app"
  const val TITLE = "title"
  const val HELP = "help"
  const val SCAN = "scan"
  const val REFRESH = "refresh"
  const val EXPIRED = "expired"
  const val CHOOSE = "choose"
  const val SEND = "send"
  const val NOTICE = "notice"
  const val SENDING = "sending"
  const val FAILED = "failed"
  const val CONNECTED = "connected"
}

private val uploadLabels = mapOf(
  UploadKeys.LANGUAGE to R.string.web_language,
  UploadKeys.APP to R.string.app_name,
  UploadKeys.TITLE to R.string.wifi_title,
  UploadKeys.HELP to R.string.web_help,
  UploadKeys.SCAN to R.string.web_scan,
  UploadKeys.REFRESH to R.string.web_refresh,
  UploadKeys.EXPIRED to R.string.web_expired,
  UploadKeys.CHOOSE to R.string.web_choose,
  UploadKeys.SEND to R.string.web_send,
  UploadKeys.NOTICE to R.string.web_notice,
  UploadKeys.SENDING to R.string.web_sending,
  UploadKeys.FAILED to R.string.web_failed,
  UploadKeys.CONNECTED to R.string.wifi_connected
)

class Transfer(private val repo: Repository) {
  val status = MutableStateFlow("")
  private val pairing = Pairing()
  val paired = pairing.paired
  private val app get() = repo.app
  private var job: Job? = null
  @Volatile private var server: TransferServer? = null

  fun approve(value: String): Boolean = null != server && pairing.approve(value)

  fun start() {
    if (!(job?.isCompleted ?: true)) {
      return
    }
    status.value = repo.strings.getString(R.string.wifi_connecting)
    job = repo.scope.launch(Dispatchers.IO) {
      try {
        val manager = requireNotNull(app.getSystemService(ConnectivityManager::class.java))
        WifiNetworks(manager).use { wifi ->
          val endpoint = wifi.awaitEndpoint()
          if (null == endpoint) {
            repo.notice(repo.strings.getString(if (wifi.connected) { R.string.wifi_no_address } else { R.string.wifi_required }))
            return@launch
          }
          val callbacks = Uploads(this)
          val address = endpoint.address
          TransferServer(endpoint.network.networkHandle, address, app.cacheDir.absolutePath, resources(), callbacks).use { listener ->
            check(0 < listener.port)
            callbacks.listener = listener
            server = listener
            val watch = launch {
              wifi.awaitLoss(endpoint)
              listener.close()
            }
            try {
              currentCoroutineContext().ensureActive()
              status.value = "${TRANSFER_URL_PREFIX}$address:${listener.port}/"
              check(listener.run())
            } finally {
              watch.cancel()
            }
          }
        }
      } catch (x: Throwable) {
        if (x is CancellationException) {
          throw x
        }
        if (isActive) {
          repo.notice(repo.strings.getString(R.string.wifi_start_failed))
        }
      } finally {
        server = null
        status.value = ""
        pairing.clear()
      }
    }
  }

  fun stop() {
    job?.cancel()
    server?.close()
    pairing.clear()
    status.value = ""
  }

  private fun resources(): Array<ByteArray> {
    val template = app.assets.open(UPLOAD_PAGE).bufferedReader().use { it.readText() }
    val html = uploadPlaceholder.replace(template) {
      TextUtils.htmlEncode(repo.strings.getString(uploadLabels.getValue(it.groupValues[1])))
    }
    return arrayOf(html, repo.strings.getString(R.string.web_invalid), repo.strings.getString(R.string.web_denied),
      repo.strings.getString(R.string.imported), repo.strings.getString(R.string.web_duplicate), repo.strings.getString(R.string.web_failed))
      .map { it.toByteArray() }.toTypedArray()
  }

  private inner class Uploads(private val scope: CoroutineScope) : TransferServer.Listener {
    lateinit var listener: TransferServer
    override fun pair() = pairing.response()
    override fun status(token: String) = pairing.status(token)

    override fun save(id: Long, fd: Int, filename: String): Boolean {
      if (!scope.isActive) {
        return false
      }
      return try {
        val name = URLDecoder.decode(filename, Charsets.UTF_8.name()).substringAfterLast('/').substringAfterLast('\\')
        require(name.isNotBlank() && name.none { it.isISOControl() })
        val file = ParcelFileDescriptor.fromFd(fd)
        scope.launch {
          try {
            val imported = ParcelFileDescriptor.AutoCloseInputStream(file).use { repo.receive(it, name) }
            listener.complete(id, if (imported) { 1 } else { 0 })
          } catch (x: Throwable) {
            if (x is CancellationException) {
              throw x
            }
            listener.complete(id, -1)
            repo.notice(repo.strings.getString(R.string.web_failed))
          }
        }.invokeOnCompletion { file.close() }
        true
      } catch (x: Throwable) {
        false
      }
    }
  }
}
