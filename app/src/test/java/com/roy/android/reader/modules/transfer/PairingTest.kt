package com.roy.android.reader.modules.transfer

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTest {
  @Test
  fun browserImageDecodesToTheOneTimeCode() {
    val pairing = Pairing { 1L }
    val data = JSONObject(String(pairing.response(), Charsets.UTF_8))
    val size = data.getInt(Pairing.KEY_SIZE)
    val pixels = data.getString(Pairing.KEY_PIXELS)
    val token = data.getString(Pairing.KEY_TOKEN)
    assertEquals(size * size, pixels.length)
    val side = size * 4
    val image = IntArray(side * side) { index ->
      val x = index % side / 4
      val y = index / side / 4
      if ('1' == pixels[y * size + x]) { 0xff000000.toInt() } else { 0xffffffff.toInt() }
    }
    val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, image)))
    val code = QRCodeReader().decode(bitmap).text
    assertFalse(code.contains(token))
    assertEquals(1, pairing.status(token))
    assertTrue(pairing.approve(code))
    assertEquals(2, pairing.status(token))
  }

  @Test
  fun scanApprovesOnlyTheSelectedTabAndCannotBeReplayed() {
    val pairing = Pairing { 1L }
    val (first, code) = pairing.issue()
    val (other, otherCode) = pairing.issue()
    assertEquals(1, pairing.status(first))
    assertFalse(pairing.approve(first))
    assertTrue(pairing.approve(code))
    assertFalse(pairing.approve(code))
    assertFalse(pairing.approve(otherCode))
    assertEquals(2, pairing.status(first))
    assertEquals(0, pairing.status(other))
    assertEquals(0, pairing.status(code))
    assertTrue(pairing.paired.value)
  }

  @Test
  fun expiredCodesAndDisconnectedBrowsersCannotUpload() {
    var time = 100L
    val pairing = Pairing { time }
    val (expired, oldCode) = pairing.issue()
    time += 120000L
    assertEquals(0, pairing.status(expired))
    assertFalse(pairing.approve(oldCode))
    val (first, firstCode) = pairing.issue()
    assertTrue(pairing.approve(firstCode))
    val (second, secondCode) = pairing.issue()
    assertEquals(2, pairing.status(first))
    assertTrue(pairing.approve(secondCode))
    assertEquals(0, pairing.status(first))
    assertEquals(2, pairing.status(second))
    pairing.clear()
    assertFalse(pairing.paired.value)
    assertEquals(0, pairing.status(second))
  }
}
