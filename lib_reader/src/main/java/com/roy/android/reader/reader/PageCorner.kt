package com.roy.android.reader.reader

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

internal enum class PageCorner(val right: Boolean, val bottom: Boolean) {
  TOP_LEFT(false, false),
  TOP_RIGHT(true, false),
  BOTTOM_LEFT(false, true),
  BOTTOM_RIGHT(true, true);

  val direction get() = if (right) { 1 } else { -1 }
  fun inward(dx: Float) = if (right) { -dx } else { dx }

  fun startsFold(dx: Float, dy: Float) = inward(dx) > .5f * abs(dy)

  fun commits(distance: Float, width: Float, velocityX: Float, flingThreshold: Float): Boolean {
    val speed = inward(velocityX)
    return when {
      0f >= distance           -> false
      speed >= flingThreshold  -> true
      speed <= -flingThreshold -> false
      else                     -> distance >= .24f * width
    }
  }

  companion object {
    fun straight(y: Float, height: Float) = y in (height / 3f)..(height * 2f / 3f)

    fun forTurn(next: Boolean, y: Float, height: Float): PageCorner {
      return if (y >= height / 2f) {
        if (next) { BOTTOM_RIGHT } else { BOTTOM_LEFT }
      } else {
        if (next) { TOP_RIGHT } else { TOP_LEFT }
      }
    }

    fun hit(x: Float, y: Float, width: Float, height: Float, edge: Float, mode: Mode, eink: Boolean): PageCorner? {
      if (eink || Mode.SCROLL == mode || Mode.INSTANT == mode || x !in 0f..width || y !in 0f..height || 0f >= width || 0f >= height) {
        return null
      }
      if (min(x, width - x) > edge || min(y, height - y) > edge) {
        return null
      }
      return forTurn(x >= width / 2f, y, height)
    }
  }
}

/**
 * The crease bisects the segment between the resting corner and the dragged tip.
 * Compute in distances from that corner, then mirror the result into view coordinates.
 */
internal class CornerFold(val corner: PageCorner, val width: Float, val height: Float, val straight: Boolean = false, val spread: Boolean = false) {
  // Width belongs to one leaf. The tip, crease and touch coordinates stay in window space.
  val originX = when {
    !corner.right -> 0f
    spread        -> 2f * width
    else          -> width
  }
  val originY = if (corner.bottom) { height } else { 0f }
  val leafLeft = if (spread && corner.right) { width } else { 0f }
  private val signX = if (corner.right) { -1f } else { 1f }
  private val signY = if (corner.bottom) { -1f } else { 1f }
  var reach = 0f
    private set
  var lift = 0f
    private set
  var distance = 0f
    private set
  var normalX = 0f
    private set
  var normalY = 0f
    private set
  var startX = originX
    private set
  var endX = originX
    private set
  var endY = originY
    private set
  var crossesPage = false
    private set
  val tipX get() = originX + signX * reach
  val tipY get() = originY + signY * lift
  val farY get() = height - originY

  // Flatten the rounded tangent as it approaches the spine or it would cross the binding.
  val bend: Float
    get() {
      val span = abs(startX - originX)
      return if (spread && 0f < span) { ((width - span) / span).coerceIn(0f, .5f) } else { .5f }
    }
  val creaseX get() = startX + signX * reach * bend * .25f
  val creaseY get() = originY + signY * lift * bend * .25f
  val sideControl get() = if (0f == lift) { Float.POSITIVE_INFINITY } else { distance * distance / (2f * lift) }

  fun follow(gripX: Float, x: Float, y: Float, minimumGrip: Float) {
    val travel = corner.inward(x - gripX).coerceAtLeast(0f)
    val gap = abs(gripX - originX)
    val offset = if (spread) { min(gap, width * .3f) } else { gap }
    val grip = min(1f, travel / maxOf(minimumGrip, min(offset, width * .22f)))
    val horizontal = travel + offset * grip
    val vertical = if (corner.bottom) { height - y } else { y }
    val rise = if (straight) { 0f } else { vertical.coerceIn(0f, height) * grip }
    // Keep the outer tangent on the page during a steep pull. Preserve the finger's angle.
    val squared = horizontal * horizontal + rise * rise
    val scale = when {
      0f == squared -> 0f
      spread        -> 1f
      else          -> min(1f, width * horizontal * (4f / 3f) / squared)
    }
    pull(horizontal * scale, rise * scale)
  }

  fun pull(horizontal: Float, vertical: Float) {
    reach = horizontal.coerceIn(0f, 2f * width)
    // The tip cannot move farther from the fixed spine than one page width.
    val limit = sqrt(reach * (2f * width - reach))
    lift = if (straight) { 0f } else { vertical.coerceIn(0f, min(height, limit)) }
    val halfSquared = .5f * (reach * reach + lift * lift)
    distance = sqrt(2f * halfSquared)
    if (0f == distance) {
      normalX = 0f
      normalY = 0f
      startX = originX
      endX = originX
      endY = originY
      crossesPage = false
      return
    }
    normalX = signX * reach / distance
    normalY = signY * lift / distance
    startX = originX + signX * min(width, halfSquared / reach)
    // A nearly horizontal pull crosses the opposite horizontal edge instead of the side.
    crossesPage = halfSquared >= height * lift
    if (crossesPage) {
      endX = originX + signX * ((halfSquared - height * lift) / reach).coerceIn(0f, width)
      endY = farY
    } else {
      endX = originX
      endY = originY + signY * (halfSquared / lift)
    }
  }

  fun reflectX(x: Float, y: Float) = x + 2f * normalX * ((startX - x) * normalX + (originY - y) * normalY)
  fun reflectY(x: Float, y: Float) = y + 2f * normalY * ((startX - x) * normalX + (originY - y) * normalY)
}
