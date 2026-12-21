package com.roy.android.reader.modules.transfer

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.Closeable
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

internal class ReceiverWifi(context: Context) : ConnectivityManager.NetworkCallback(), Closeable {
  private val manager = checkNotNull(context.applicationContext.getSystemService(ConnectivityManager::class.java))
  private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
  private val links = MutableStateFlow<Map<Network, LinkProperties?>?>(emptyMap())
  private var registered = false
  private var temporaryId = -1
  private lateinit var peer: Inet4Address
  private lateinit var endpoint: WifiEndpoint

  suspend fun connect(ssid: String, password: String, wpa3: Boolean, address: String): WifiEndpoint {
    try {
      currentCoroutineContext().ensureActive()
      // DirectInvitation only accepts dotted IPv4. Never resolve an invitation through DNS.
      peer = InetAddress.getByAddress(address.split('.').map { it.toInt().toByte() }.toByteArray()) as Inet4Address
      require(peer.isSiteLocalAddress)
      request(ssid, password, wpa3)
      endpoint = withTimeoutOrNull(60.seconds) {
        links.mapNotNull { networks ->
          if (null == networks) {
            throw IOException()
          }
          networks.firstNotNullOfOrNull { (network, properties) ->
            localAddress(network, properties)?.let { WifiEndpoint(network, it) }
          }
        }.first()
      } ?: throw IOException()
      return endpoint
    } catch (x: Throwable) {
      close()
      throw x
    }
  }

  suspend fun awaitLoss() {
    links.first { networks ->
      null == networks || endpoint.network !in networks ||
        endpoint.address != localAddress(endpoint.network, networks[endpoint.network])
    }
  }

  @Synchronized
  private fun request(ssid: String, password: String, wpa3: Boolean) {
    check(!registered && null != links.value)
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      // Only the transfer socket will use this network. Leave the process default untouched.
      manager.requestNetwork(hotspotRequest(ssid, password, wpa3), this)
    } else {
      if (wpa3) {
        throw IOException()
      }
      joinLegacy(ssid, password)
      manager.registerNetworkCallback(wifiTransferRequest(), this)
    }
    registered = true
  }

  @RequiresApi(Build.VERSION_CODES.Q)
  private fun hotspotRequest(ssid: String, password: String, wpa3: Boolean): NetworkRequest {
    val specifier = WifiNetworkSpecifier.Builder().setSsid(ssid)
    if (wpa3) {
      specifier.setWpa3Passphrase(password)
    } else {
      specifier.setWpa2Passphrase(password)
    }
    return NetworkRequest.Builder()
      .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
      .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
      .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      .setNetworkSpecifier(specifier.build())
      .build()
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  private fun joinLegacy(ssid: String, password: String) {
    val service = wifi ?: throw IOException()
    if (!service.isWifiEnabled || ssid.any { '"' == it || '\\' == it } || password.any { '"' == it || '\\' == it }) {
      throw IOException()
    }
    // addNetwork can update a saved entry with the same SSID. Only create fresh configurations.
    val quoted = "\"" + ssid + "\""
    val hex = ssid.encodeToByteArray().joinToString("") { "%02x".format(it) }
    val saved = service.configuredNetworks ?: throw IOException()
    if (saved.any { quoted == it.SSID || ssid == it.SSID || hex.equals(it.SSID, ignoreCase = true) }) {
      throw IOException()
    }
    val config = WifiConfiguration().apply {
      this.SSID = quoted
      this.preSharedKey = "\"" + password + "\""
      this.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
    }
    val id = service.addNetwork(config)
    if (0 > id || saved.any { id == it.networkId }) {
      throw IOException()
    }
    temporaryId = id
    if (!service.enableNetwork(id, true)) {
      throw IOException()
    }
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  private fun localAddress(network: Network, properties: LinkProperties?): String? {
    // Android 7 does not guarantee an initial onLinkPropertiesChanged after onAvailable.
    val current = if (null == properties && Build.VERSION_CODES.O > Build.VERSION.SDK_INT) {
      manager.getLinkProperties(network)
    } else {
      properties
    } ?: return null
    for (link in current.linkAddresses) {
      val local = link.address as? Inet4Address ?: continue
      if (!local.isSiteLocalAddress || local == peer || link.prefixLength !in 1..31) {
        continue
      }
      val mask = -1 shl (32 - link.prefixLength)
      val difference = ByteBuffer.wrap(local.address).int xor ByteBuffer.wrap(peer.address).int
      if (0 != (difference and mask)) {
        continue
      }
      if (Build.VERSION_CODES.Q > Build.VERSION.SDK_INT) {
        // The legacy callback sees all Wi-Fi links, including the one we are leaving.
        val info = wifi?.connectionInfo ?: continue
        if (temporaryId != info.networkId || info.ipAddress != ByteBuffer.wrap(local.address).order(ByteOrder.nativeOrder()).int) {
          continue
        }
      }
      return local.hostAddress
    }
    return null
  }

  override fun onAvailable(network: Network) {
    links.update { networks ->
      when {
        null == networks                               -> null
        Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT -> mapOf(network to null)
        else                                           -> networks + (network to null)
      }
    }
  }

  override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
    links.update { networks ->
      if (null != networks && network in networks) {
        networks + (network to linkProperties)
      } else {
        networks
      }
    }
  }

  override fun onLost(network: Network) {
    links.update { networks ->
      if (null != networks && network in networks && Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
        null
      } else {
        networks?.minus(network)
      }
    }
  }

  override fun onUnavailable() {
    links.value = null
  }

  @Synchronized
  @Suppress("DEPRECATION")
  override fun close() {
    links.value = null
    try {
      if (registered) {
        registered = false
        manager.unregisterNetworkCallback(this)
      }
    } finally {
      if (0 <= temporaryId) {
        val id = temporaryId
        temporaryId = -1
        wifi?.removeNetwork(id)
      }
    }
  }
}
