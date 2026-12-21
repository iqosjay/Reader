package com.roy.android.reader.modules.transfer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.transfer.DirectTransfer
import java.io.File
import java.security.MessageDigest
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DirectTransferTest {
  @Test
  fun wrongKeyLeavesInvitationAvailableForAnAcknowledgedTransfer() = withPhones {
    val wrongKey = secret.clone()
    wrongKey[0] = (wrongKey[0].toInt() xor 1).toByte()
    assertEquals(DirectTransfer.FAILED, receive(wrongKey))
    assertFalse(sending.isCompleted)
    assertTrue(received.isEmpty())
    assertEquals(0L, destination.statSize)

    assertEquals(DirectTransfer.DELIVERED, receive(secret))
    assertEquals(DirectTransfer.DELIVERED, sending.await())
    assertEquals(sent, received)
    assertEquals(0L, received.first())
    assertEquals(payload.size.toLong(), received.last())
    assertTrue(2 < received.size && received.zipWithNext().all { (from, to) -> from < to })
    // Import reads from this same descriptor without seeking after native pwrite.
    ParcelFileDescriptor.AutoCloseInputStream(destination).use {
      assertArrayEquals(payload, it.readBytes())
    }
  }

  @Test
  fun closingMidFileNeverAcknowledgesPartialContent() = withPhones {
    assertEquals(DirectTransfer.FAILED, receive(secret, cancelAfterBlock = true))
    assertEquals(DirectTransfer.FAILED, sending.await())
    assertTrue(destination.statSize in 1L until payload.size.toLong())
  }

  @Test
  fun hotspotListenerUsesAnExplicitAddressAndReceiverRequiresANetwork() = withPhones(hotspot = true) {
    DirectTransfer(0L, "0.0.0.0", "", 0, source, payload.size.toLong(), filename, book, secret) { _, _ -> }.use {
      assertEquals(0, it.port)
    }
    DirectTransfer(0L, wifi.address, wifi.address, sender.port, destination.fd, payload.size.toLong(), "", book, secret) { _, _ -> }.use {
      assertEquals(0, it.port)
    }
    assertEquals(DirectTransfer.DELIVERED, receive(secret))
    assertEquals(DirectTransfer.DELIVERED, sending.await())
    assertEquals(payload.size.toLong(), destination.statSize)
  }

  private fun withPhones(hotspot: Boolean = false, test: suspend Phones.() -> Unit) = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    if (37 <= Build.VERSION.SDK_INT) {
      assumeTrue("Local network permission required", PackageManager.PERMISSION_GRANTED == context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK))
    }
    val manager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    val endpoint = WifiNetworks(manager).use { it.awaitEndpoint() }
    assumeTrue("Private IPv4 Wi-Fi address required", null != endpoint)
    val wifi = requireNotNull(endpoint)
    // Use the real interface for both sockets without contacting a separate device.
    val senderNetwork = if (hotspot) { 0L } else { wifi.network.networkHandle }
    val bytes = ByteArray(3 * 65536 + 17) { (it * 31 + it / 65536).toByte() }
    temporaryFile(context, bytes) { source ->
      temporaryFile(context, null) { destination ->
        // Closing both sockets on timeout wakes epoll before the borrowed descriptors are released.
        withTimeout(25.seconds) {
          Phones(this, wifi, senderNetwork, source.fd, destination, bytes).use { phones ->
            assertTrue(0 < phones.sender.port)
            phones.test()
          }
        }
      }
    }
  }

  private inline fun temporaryFile(context: Context, contents: ByteArray?, block: (ParcelFileDescriptor) -> Unit) {
    val file = File.createTempFile("reader-transfer-", ".tmp", context.cacheDir)
    try {
      contents?.let { file.writeBytes(it) }
      val mode = if (null == contents) { ParcelFileDescriptor.MODE_READ_WRITE } else { ParcelFileDescriptor.MODE_READ_ONLY }
      ParcelFileDescriptor.open(file, mode).use {
        assertTrue(file.delete())
        block(it)
      }
    } finally {
      if (file.exists()) {
        file.delete()
      }
    }
  }

  private class Phones(
    private val scope: CoroutineScope,
    val wifi: WifiEndpoint,
    senderNetwork: Long,
    val source: Int,
    val destination: ParcelFileDescriptor,
    val payload: ByteArray
  ) : AutoCloseable {
    val filename = "随笔 📖.txt"
    val book = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
    val secret = DirectInvitation.newSecret()
    val sent = mutableListOf<Long>()
    val received = mutableListOf<Long>()
    val sender = DirectTransfer(senderNetwork, wifi.address, "", 0, source, payload.size.toLong(), filename, book, secret) { bytes, _ ->
      sent.add(bytes)
    }
    val sending = scope.async(Dispatchers.IO) { sender.run() }

    suspend fun receive(key: ByteArray, cancelAfterBlock: Boolean = false): Int {
      lateinit var receiver: DirectTransfer
      receiver = DirectTransfer(
        wifi.network.networkHandle, wifi.address, wifi.address, sender.port, destination.fd, payload.size.toLong(), "", book, key
      ) { bytes, name ->
        assertEquals(filename, name)
        received.add(bytes)
        if (cancelAfterBlock && 0L < bytes) {
          receiver.close()
        }
      }
      return receiver.use {
        assertTrue(0 < it.port)
        scope.async(Dispatchers.IO) { receiver.run() }.await()
      }
    }

    override fun close() = sender.close()
  }
}
