package com.roy.android.reader.modules.transfer

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import java.io.Closeable
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

internal data class WifiEndpoint(val network: Network, val address: String)

internal fun Iterable<InetAddress>.transferAddresses(): List<String> =
  filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.mapNotNull { it.hostAddress }

// A VPN can advertise its underlying Wi-Fi transport as well as TRANSPORT_VPN.
internal fun wifiTransferRequest(): NetworkRequest = NetworkRequest.Builder()
  .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
  .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
  .build()

internal class WifiNetworks(private val manager: ConnectivityManager) : ConnectivityManager.NetworkCallback(), Closeable {
  private val links = MutableStateFlow<Map<Network, LinkProperties?>>(emptyMap())
  val connected get() = links.value.isNotEmpty()

  init {
    manager.registerNetworkCallback(wifiTransferRequest(), this)
  }

  override fun onAvailable(network: Network) {
    links.update { it + (network to null) }
  }

  override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
    links.update { it + (network to linkProperties) }
  }

  override fun onLost(network: Network) {
    links.update { it - network }
  }

  private fun addresses(network: Network, properties: LinkProperties?): List<String> {
    // Android 7 does not guarantee an initial onLinkPropertiesChanged after onAvailable.
    val current = if (null == properties && Build.VERSION_CODES.O > Build.VERSION.SDK_INT) {
      manager.getLinkProperties(network)
    } else {
      properties
    }
    return current?.linkAddresses.orEmpty().map { it.address }.transferAddresses()
  }

  suspend fun awaitEndpoint(): WifiEndpoint? = withTimeoutOrNull(2.seconds) {
    links.mapNotNull { networks ->
      networks.firstNotNullOfOrNull { (network, properties) ->
        addresses(network, properties).firstOrNull()?.let { WifiEndpoint(network, it) }
      }
    }.first()
  }

  suspend fun awaitLoss(endpoint: WifiEndpoint) {
    links.first { networks ->
      endpoint.network !in networks || endpoint.address !in addresses(endpoint.network, networks[endpoint.network])
    }
  }

  override fun close() {
    manager.unregisterNetworkCallback(this)
  }
}
