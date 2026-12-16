package com.roy.android.reader.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sqrt

internal enum class ArcFace { PAGE, LEFT, RIGHT }

internal class ArcRenderer(private val width: Int, private val height: Int) {
  private val mesh = ArcMesh()
  private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
  private var buffer: Bitmap? = null
  private var captured: ArcFace? = null
  private var unavailable = false

  fun finish() {
    captured = null
    unavailable = false
  }

  private fun allocate(): Bitmap {
    // A single full sheet is enough for both directions. Cap its cost on tablets and small heaps.
    val pixels = minOf(3_200_000L, Runtime.getRuntime().maxMemory() / 64L)
    val scale = sqrt(pixels.toFloat() / width / height).coerceAtMost(1f)
    val w = (width * scale).toInt().coerceAtLeast(1)
    val h = (height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  }

  fun draw(canvas: Canvas, edge: Float, face: ArcFace = ArcFace.PAGE, drawSheet: (Canvas) -> Unit): Boolean {
    if (unavailable) {
      return false
    }
    try {
      val sheet = buffer ?: allocate().also { buffer = it }
      if (face != captured) {
        // Reuse the buffer until the moving leaf crosses the spine and changes faces.
        val target = Canvas(sheet)
        target.scale(sheet.width.toFloat() / width, sheet.height.toFloat() / height)
        drawSheet(target)
        captured = face
      }
      mesh.project(width.toFloat(), height.toFloat(), edge, hinged = ArcFace.PAGE != face)
      canvas.drawBitmapMesh(sheet, ArcMesh.COLUMNS, ArcMesh.ROWS, mesh.vertices, 0, null, 0, paint)
      return true
    } catch (x: Throwable) {
      if (x !is OutOfMemoryError && x !is IllegalArgumentException && x !is IllegalStateException) {
        throw x
      }
      // Keep this turn usable without trying to allocate the same bitmap on every frame.
      buffer = null
      unavailable = true
      return false
    }
  }
}
