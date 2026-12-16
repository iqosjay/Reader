package com.roy.android.reader.modules.transfer

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import com.roy.android.reader.R
import com.roy.android.reader.common.transfer.TransferServer
import com.roy.android.reader.data.Repository
import java.net.Inet4Address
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
        val network = manager.activeNetwork
        val capabilities = network?.let { manager.getNetworkCapabilities(it) }
        if (null == network || !(capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ?: false)) {
          repo.notice(repo.strings.getString(R.string.wifi_required))
          return@launch
        }
        val address = manager.getLinkProperties(network)?.linkAddresses?.map { it.address }
          ?.filterIsInstance<Inet4Address>()?.firstOrNull { it.isSiteLocalAddress }?.hostAddress
        if (null == address) {
          repo.notice(repo.strings.getString(R.string.wifi_no_address))
          return@launch
        }
        val callbacks = Uploads(this)
        TransferServer(address, app.cacheDir.absolutePath, resources(), callbacks).use { listener ->
          check(0 < listener.port)
          callbacks.listener = listener
          server = listener
          val watch = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(lost: Network) {
              if (lost == network) {
                listener.close()
              }
            }

            override fun onAvailable(available: Network) {
              if (available != network) {
                listener.close()
              }
            }
          }
          manager.registerDefaultNetworkCallback(watch)
          try {
            currentCoroutineContext().ensureActive()
            status.value = "http://$address:${listener.port}/"
            check(listener.run())
          } finally {
            manager.unregisterNetworkCallback(watch)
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
    val template = app.assets.open("upload.html").bufferedReader().use { it.readText() }
    val labels = mapOf(
      "lang" to R.string.web_language,
      "app" to R.string.app_name,
      "title" to R.string.wifi_title,
      "help" to R.string.web_help,
      "scan" to R.string.web_scan,
      "refresh" to R.string.web_refresh,
      "expired" to R.string.web_expired,
      "choose" to R.string.web_choose,
      "send" to R.string.web_send,
      "notice" to R.string.web_notice,
      "sending" to R.string.web_sending,
      "failed" to R.string.web_failed,
      "connected" to R.string.wifi_connected
    )
    val html = Regex("""\{\{([a-z]+)\}\}""").replace(template) {
      TextUtils.htmlEncode(repo.strings.getString(labels.getValue(it.groupValues[1])))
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
        val name = URLDecoder.decode(filename, "UTF-8").substringAfterLast('/').substringAfterLast('\\')
        require(name.isNotBlank() && name.none { it.isISOControl() })
        val file = ParcelFileDescriptor.fromFd(fd)
        scope.launch {
          try {
            val imported = ParcelFileDescriptor.AutoCloseInputStream(file).use { repo.receive(it, name) }
            listener.complete(id, if (imported) 1 else 0)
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
