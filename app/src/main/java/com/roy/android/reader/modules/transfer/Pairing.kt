package com.roy.android.reader.modules.transfer

import android.os.SystemClock
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

internal class Pairing(private val clock: () -> Long = SystemClock::elapsedRealtime) {
  private data class Ticket(val code: String, val expires: Long)
  private val random = SecureRandom()
  private val tickets = linkedMapOf<String, Ticket>()
  private var authorized: String? = null
  val paired = MutableStateFlow(false)

  private fun nonce(): String {
    val bytes = ByteArray(32)
    random.nextBytes(bytes)
    val alphabet = "0123456789abcdef"
    return buildString(64) {
      for (byte in bytes) {
        val value = byte.toInt() and 255
        append(alphabet[value ushr 4])
        append(alphabet[value and 15])
      }
    }
  }

  @Synchronized
  internal fun issue(): Pair<String, String> {
    val now = clock()
    tickets.entries.removeAll { it.value.expires <= now }
    if (16 <= tickets.size) {
      tickets.remove(tickets.keys.first())
    }
    // A photographed QR can confirm a pending tab but cannot be used as an upload credential.
    val token = nonce()
    val code = "reader://transfer/${nonce()}"
    tickets[token] = Ticket(code, now + 120000L)
    return token to code
  }

  fun response(): ByteArray {
    val (token, code) = issue()
    val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 0, 0)
    val pixels = buildString {
      for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
          append(if (matrix[x, y]) '1' else '0')
        }
      }
    }
    return JSONObject().put("token", token).put("size", matrix.width).put("pixels", pixels).toString().toByteArray()
  }

  @Synchronized
  fun approve(code: String): Boolean {
    val now = clock()
    val entry = tickets.entries.firstOrNull { it.value.code == code && now < it.value.expires } ?: return false
    authorized = entry.key
    tickets.clear()
    paired.value = true
    return true
  }

  @Synchronized
  fun status(token: String): Int = when {
    token == authorized                        -> 2
    clock() < (tickets[token]?.expires ?: 0L) -> 1
    else                                       -> 0
  }

  @Synchronized
  fun clear() {
    authorized = null
    tickets.clear()
    paired.value = false
  }
}
