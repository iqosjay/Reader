package com.roy.android.reader.modules.transfer

import android.util.Base64
import com.roy.android.reader.common.transfer.DirectTransfer
import java.security.SecureRandom

// The sender owns the deadline. The phones do not need synchronised clocks.
internal class DirectInvitation(
  val hotspot: HotspotInfo,
  val port: Int,
  val size: Long,
  val bookId: String,
  val secret: ByteArray
) {
  val address get() = hotspot.address

  fun encode(): String {
    val mode = if (hotspot.wpa3) { WPA3 } else { WPA2 }
    val ssid = encodeBytes(hotspot.ssid.encodeToByteArray(throwOnInvalidSequence = true))
    val password = encodeBytes(hotspot.password.encodeToByteArray(throwOnInvalidSequence = true))
    return "$PREFIX$address:$port/$size/$bookId/$mode/$ssid/$password/${encodeBytes(secret)}"
  }

  companion object {
    private const val PREFIX = "reader://direct/v2/"
    private const val WPA2 = "2"
    private const val WPA3 = "3"
    private const val MAX_LENGTH = 290
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    private val fields = Regex(
      """([0-9]{1,3}(?:\.[0-9]{1,3}){3}):([1-9][0-9]{3,4})/([1-9][0-9]{0,8})/([a-f0-9]{64})/""" +
        """($WPA2|$WPA3)/([a-zA-Z0-9_-]{2,43})/([a-zA-Z0-9_-]{11,84})/([a-zA-Z0-9_-]{43})"""
    )

    fun newSecret() = ByteArray(32).also { SecureRandom().nextBytes(it) }

    private fun encodeBytes(value: ByteArray) = Base64.encodeToString(value, FLAGS)

    private fun decodeBytes(value: String): ByteArray? {
      // The regex restricts the alphabet. Reject incomplete groups and non-zero padding bits too.
      if (1 == value.length % 4) {
        return null
      }
      return Base64.decode(value, FLAGS).takeIf { value == encodeBytes(it) }
    }

    private fun decodeText(value: String): String? {
      val bytes = decodeBytes(value) ?: return null
      // A replacement character silently introduced by UTF-8 decoding would select the wrong network.
      return bytes.toString(Charsets.UTF_8).takeIf { bytes.contentEquals(it.encodeToByteArray()) }
    }

    fun parse(value: String): DirectInvitation? {
      if (MAX_LENGTH < value.length || !value.startsWith(PREFIX)) {
        return null
      }
      val match = fields.matchEntire(value.substring(PREFIX.length)) ?: return null
      val (address, port, size, bookId, mode, encodedSSID, encodedPassword, encodedSecret) = match.destructured
      val parts = address.split('.').map { it.toInt() }
      if (parts.any { 255 < it } || address != parts.joinToString(".") || port.toInt() !in 1024..65535 ||
        DirectTransfer.MAX_SIZE < size.toLong()
      ) {
        return null
      }
      // Never resolve hostnames or direct a scanner at a public or loopback address.
      if (10 != parts[0] && !(172 == parts[0] && parts[1] in 16..31) && !(192 == parts[0] && 168 == parts[1])) {
        return null
      }
      val ssid = decodeText(encodedSSID) ?: return null
      val password = decodeText(encodedPassword) ?: return null
      val secret = decodeBytes(encodedSecret) ?: return null
      if (ssid.encodeToByteArray().size !in 1..32 || ssid.any { it.isISOControl() } ||
        password.length !in 8..63 || password.any { it !in ' '..'~' } || 32 != secret.size
      ) {
        return null
      }
      val hotspot = HotspotInfo(ssid, password, WPA3 == mode, address)
      return DirectInvitation(hotspot, port.toInt(), size.toLong(), bookId, secret)
    }
  }
}
