package com.roy.android.reader.modules.main

// All tracks use the same clock. A new tap takes its starting pose from the last rendered frame.
internal data class FloatingMenuMotion(
  val button: Float = 0f,
  val scrim: Float = 0f,
  val device: Float = 0f,
  val network: Float = 0f
) {
  fun towards(open: Boolean, fraction: Float): FloatingMenuMotion {
    val time = fraction.coerceIn(0f, 1f) * duration(open)
    if (open) {
      return FloatingMenuMotion(
        reveal(button, time, 156f),
        reveal(scrim, time, 136f),
        unfold(device, time - 60f),
        unfold(network, time - 32f)
      )
    }
    return FloatingMenuMotion(
      hide(button, time, 144f),
      hide(scrim, time, 240f),
      hide(device, time, 124f),
      hide(network, time - 26f, 124f)
    )
  }

  private fun reveal(start: Float, time: Float, duration: Float) = start + (1f - start) * ease(time / duration)
  private fun hide(start: Float, time: Float, duration: Float) = start * (1f - ease(time / duration))

  private fun ease(fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }

  private fun unfold(start: Float, time: Float): Float {
    if (0f >= time) {
      return start
    }
    // A short overshoot belongs to the capsule edge. Its text stays at the measured size.
    val remaining = (1f - time / 212f).coerceAtLeast(0f)
    return 1f - (1f - start) * remaining * remaining * (2.05f * remaining - 1.05f)
  }

  companion object {
    fun duration(open: Boolean) = if (open) { 300L } else { 240L }
  }
}
