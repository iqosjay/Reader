package com.roy.android.reader.modules.transfer

import android.Manifest
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.roy.android.reader.common.transfer.DirectTransfer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DirectInvitationTest {
  private val bookId = "a".repeat(64)
  private val key = ByteArray(32) { it.toByte() }

  private fun code(
    address: String = "192.168.10.42",
    port: Int = 40123,
    size: Long = 8192L,
    ssid: String = "书架/Reader+📚",
    password: String = "r/A +?#=",
    wpa3: Boolean = false
  ) = DirectInvitation(HotspotInfo(ssid, password, wpa3, address), port, size, bookId, key).encode()

  @Test
  fun onlyPhoneTransfersRequestHotspotPermissions() {
    val browser = TransferRequest.Browser
    val local = Manifest.permission.ACCESS_LOCAL_NETWORK
    val nearby = Manifest.permission.NEARBY_WIFI_DEVICES
    assertTrue(transferPermissions(browser, 32).isEmpty())
    assertTrue(transferPermissions(browser, 36).isEmpty())
    assertEquals(listOf(local), transferPermissions(browser, 37))
    val receiver = TransferRequest.Receive(requireNotNull(DirectInvitation.parse(code())))
    for (request in listOf(TransferRequest.Send(bookId), receiver)) {
      assertEquals(listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), transferPermissions(request, 32))
      assertEquals(listOf(nearby), transferPermissions(request, 33))
      assertEquals(listOf(local, nearby), transferPermissions(request, 37))
    }
  }

  @Test
  fun phoneInvitationsRoundTripWithoutADnsLookup() {
    for (address in listOf("10.0.0.5", "172.16.0.2", "172.31.255.1", "192.168.10.42")) {
      val encoded = code(address, 65535, DirectTransfer.MAX_SIZE)
      val invitation = requireNotNull(DirectInvitation.parse(encoded))
      assertEquals(address, invitation.address)
      assertEquals("书架/Reader+📚", invitation.hotspot.ssid)
      assertEquals("r/A +?#=", invitation.hotspot.password)
      assertFalse(invitation.hotspot.wpa3)
      assertEquals(65535, invitation.port)
      assertEquals(DirectTransfer.MAX_SIZE, invitation.size)
      assertEquals(bookId, invitation.bookId)
      assertArrayEquals(key, invitation.secret)
      assertEquals(encoded, invitation.encode())
    }
  }

  @Test
  fun largestInvitationFitsTheQRDecoder() {
    val ssid = "📚".repeat(8)
    val password = "x".repeat(63)
    val encoded = code("192.168.255.254", 65535, DirectTransfer.MAX_SIZE, ssid, password, wpa3 = true)
    val matrix = QRCodeWriter().encode(encoded, BarcodeFormat.QR_CODE, 512, 512)
    val pixels = IntArray(matrix.width * matrix.height) {
      if (matrix[it % matrix.width, it / matrix.width]) { Color.BLACK } else { Color.WHITE }
    }
    val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
    val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    val invitation = requireNotNull(DirectInvitation.parse(decoded))
    assertEquals(ssid, invitation.hotspot.ssid)
    assertEquals(password, invitation.hotspot.password)
    assertTrue(invitation.hotspot.wpa3)
    assertEquals(encoded, invitation.encode())
  }

  @Test
  fun rejectsBrowserCodesInvalidAddressesAndOversizedFiles() {
    assertNull(DirectInvitation.parse(Pairing().issue().second))
    assertNull(DirectInvitation.parse("reader://direct/v1/192.168.1.2:40123/8192/$bookId/${code().substringAfterLast('/')}"))
    for (host in listOf("127.0.0.1", "169.254.1.2", "172.32.0.1", "203.0.113.5", "10.00.1.2", "192.168.999.1", "localhost", "::1")) {
      assertNull(DirectInvitation.parse(code(host)))
    }
    for (invalid in listOf(code(port = 80), code(port = 65536), code(size = 0L), code(size = DirectTransfer.MAX_SIZE + 1),
      code().dropLast(1), code() + "#extra", code().replace(bookId, "../secret"), code().replace("/v2/", "/v3/"))) {
      assertNull(DirectInvitation.parse(invalid))
    }
  }

  @Test
  fun rejectsInvalidHotspotCredentialsAndAmbiguousEncoding() {
    for (ssid in listOf("", "📚".repeat(8) + "x", "a\u0000b", "a\nb")) {
      assertNull(DirectInvitation.parse(code(ssid = ssid)))
    }
    for (password in listOf("", "1234567", "x".repeat(64), "1234567\n", "1234567\u007f", "1234567密")) {
      assertNull(DirectInvitation.parse(code(password = password)))
    }
    val valid = code(ssid = "a", password = "12345678")
    assertEquals("a", requireNotNull(DirectInvitation.parse(valid)).hotspot.ssid)
    for (invalid in listOf(
      valid.replace("/2/", "/0/"), valid.replace("/2/", "/4/"),
      valid.replace("/YQ/", "/YR/"), valid.replace("/YQ/", "/_w/"),
      valid.replace("/YQ/", "/YQ==/"), valid.replace("/YQ/", "/AAAAA/"),
      valid.replace("/MTIzNDU2Nzg/", "/MTIzNDU2Nzh/"), valid.dropLast(1) + "9"
    )) {
      assertNull(DirectInvitation.parse(invalid))
    }
  }

  @Test
  fun onlyOneTransportCanStartAtATime() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val idle = transferRows(context, "", false, DirectStatus.Idle).map { it.key }
    assertTrue(TransferRowKeys.SEND in idle && TransferRowKeys.RECEIVE in idle && TransferRowKeys.TOGGLE in idle)
    val browser = transferRows(context, "http://192.168.1.2:40001/", false, DirectStatus.Idle).map { it.key }
    assertTrue(TransferRowKeys.SCAN in browser && TransferRowKeys.TOGGLE in browser)
    assertFalse(TransferRowKeys.SEND in browser || TransferRowKeys.RECEIVE in browser)
    val active = transferRows(context, "", false, DirectStatus.Moving(false, "book.txt", 45)).map { it.key }
    assertTrue(TransferRowKeys.CANCEL in active)
    assertFalse(TransferRowKeys.TOGGLE in active || TransferRowKeys.SCAN in active)
  }
}
