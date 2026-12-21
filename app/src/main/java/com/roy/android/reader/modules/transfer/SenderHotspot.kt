package com.roy.android.reader.modules.transfer

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import java.io.Closeable
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class HotspotInfo(val ssid: String, val password: String, val wpa3: Boolean, val address: String)

internal class SenderHotspot(context: Context) : Closeable {
  private val app = context.applicationContext
  private val requested = AtomicBoolean()
  private val stopped = CompletableDeferred<Unit>()

  suspend fun start(): HotspotInfo {
    check(requested.compareAndSet(false, true))
    try {
      check(Build.VERSION_CODES.O <= Build.VERSION.SDK_INT)
      return withContext(Dispatchers.IO) { startHotspot() }
    } catch (x: Throwable) {
      close()
      throw x
    }
  }

  @RequiresApi(Build.VERSION_CODES.O)
  @SuppressLint("MissingPermission")
  private suspend fun startHotspot(): HotspotInfo {
    val wifi = checkNotNull(app.getSystemService(WifiManager::class.java))
    val networks = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
    val before = localAddresses()
    val grant = CompletableDeferred<WifiManager.LocalOnlyHotspotReservation>()
    stopped.invokeOnCompletion { grant.completeExceptionally(IllegalStateException()) }
    currentCoroutineContext().ensureActive()
    check(!stopped.isCompleted)
    wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
      override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
        // Android has no public cancellation API before the grant. A late grant closes immediately.
        stopped.invokeOnCompletion { reservation.close() }
        grant.complete(reservation)
      }

      override fun onStopped() {
        close()
      }

      override fun onFailed(reason: Int) {
        close()
      }
    }, Handler(Looper.getMainLooper()))
    val reservation = checkNotNull(withTimeoutOrNull(20.seconds) { grant.await() })
    // The radio can be ready before Android assigns the local IPv4 address.
    val address = checkNotNull(withTimeoutOrNull(8.seconds) {
      var candidate: String?
      do {
        check(!stopped.isCompleted)
        candidate = try {
          networks.hotspotAddress(before)
        } catch (x: Throwable) {
          if (x !is SocketException) {
            throw x
          }
          null
        }
        if (null == candidate) {
          delay(200.milliseconds)
        }
      } while (null == candidate)
      candidate
    })
    check(!stopped.isCompleted)
    return reservation.info(address)
  }

  suspend fun awaitLoss() {
    stopped.await()
  }

  override fun close() {
    stopped.complete(Unit)
  }

  @RequiresApi(Build.VERSION_CODES.O)
  @Suppress("DEPRECATION")
  private fun WifiManager.LocalOnlyHotspotReservation.info(address: String): HotspotInfo {
    val ssid: String?
    val password: String?
    val wpa3: Boolean
    if (Build.VERSION_CODES.R <= Build.VERSION.SDK_INT) {
      val config = softApConfiguration
      ssid = if (Build.VERSION_CODES.TIRAMISU <= Build.VERSION.SDK_INT) {
        config.wifiSsid?.bytes?.decodeToString(throwOnInvalidSequence = true)
      } else {
        config.ssid?.takeUnless { WifiManager.UNKNOWN_SSID == it }
      }
      password = config.passphrase
      wpa3 = when (config.securityType) {
        SoftApConfiguration.SECURITY_TYPE_WPA2_PSK,
        SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION -> false
        SoftApConfiguration.SECURITY_TYPE_WPA3_SAE            -> true
        else                                                  -> throw IllegalStateException()
      }
    } else {
      val config = checkNotNull(wifiConfiguration)
      ssid = config.SSID?.removeSurrounding("\"")
      password = config.preSharedKey?.removeSurrounding("\"")
      wpa3 = false
    }
    check(!ssid.isNullOrEmpty() && 32 >= ssid.encodeToByteArray(throwOnInvalidSequence = true).size && ssid.none { it.isISOControl() })
    check(!password.isNullOrEmpty() && password.length in 8..63 && password.all { it in ' '..'~' })
    return HotspotInfo(ssid, password, wpa3, address)
  }

  private data class LocalAddress(val device: String, val address: Inet4Address)

  private fun localAddresses(): Set<LocalAddress> = buildSet {
    val devices = NetworkInterface.getNetworkInterfaces() ?: return@buildSet
    for (device in devices) {
      if (wifiPrefixes.none { device.name.startsWith(it, ignoreCase = true) } || !device.isUp || device.isPointToPoint) {
        continue
      }
      for (address in device.inetAddresses) {
        if (address is Inet4Address && address.isSiteLocalAddress) {
          add(LocalAddress(device.name, address))
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun ConnectivityManager.hotspotAddress(before: Set<LocalAddress>): String? {
    val added = localAddresses() - before
    if (added.isEmpty()) {
      return null
    }
    // Local-only APs have no client Network. Exclude all routed links, including Wi-Fi under a VPN.
    val links = allNetworks.mapNotNull { getLinkProperties(it) }
    return added.filterNot { local ->
      links.any { it.interfaceName == local.device || it.linkAddresses.any { link -> link.address == local.address } }
    }.singleOrNull()?.address?.hostAddress
  }

  private companion object {
    val wifiPrefixes = listOf("wl", "swlan", "wifi", "softap", "ap", "br", "mld_ap")
  }
}
