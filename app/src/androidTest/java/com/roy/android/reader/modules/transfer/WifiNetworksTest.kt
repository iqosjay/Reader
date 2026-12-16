package com.roy.android.reader.modules.transfer

import android.net.NetworkCapabilities
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WifiNetworksTest {
  @Test
  @SdkSuppress(minSdkVersion = 28)
  fun wifiMustBeOutsideTheVpnAndCanBeOffline() {
    wifiTransferRequest().run {
      assertTrue(hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
      assertTrue(hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))
      assertFalse(hasTransport(NetworkCapabilities.TRANSPORT_VPN))
      assertFalse(hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
    }
  }

  @Test
  fun acceptsPrivateIpv4RangesWithoutPreferringOnePrefix() {
    val wifi = listOf("172.19.0.1", "192.168.40.70", "10.0.0.5")
    val addresses = wifi + listOf("127.0.0.1", "::1", "169.254.0.1", "172.32.0.1", "192.0.2.1")
    assertEquals(wifi, addresses.map { InetAddress.getByName(it) }.transferAddresses())
  }
}
