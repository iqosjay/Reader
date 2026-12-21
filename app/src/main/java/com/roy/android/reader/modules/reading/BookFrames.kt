package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.core.view.isVisible
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.widgets.BookCover
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Stack arguments may survive recreation. Keep screenshots out of saved state.
internal object BookFrames {
  sealed interface Frame
  class Shelf(val background: Bitmap, val cover: Bitmap, val bounds: Rect, val width: Int, val height: Int) : Frame
  class Page(val image: Bitmap) : Frame
  private class Transfer(val key: String, val id: String, val frame: Frame)

  private const val EXTRA_FRAME = "book_frame"
  // At most two full-size images coexist. Leave room for the book, font and EPUB image caches.
  private val maxPixels = minOf(3_200_000L, Runtime.getRuntime().maxMemory() / 64L).toInt()
  private val main = Handler(Looper.getMainLooper())
  private var pending: Transfer? = null
  private val expire = Runnable { pending = null }

  fun put(args: Bundle, frame: Page) {
    args.putString(EXTRA_FRAME, put(requireNotNull(args.getString(PageArgs.BOOK)), frame))
  }

  fun put(bookId: String, frame: Frame): String {
    val key = UUID.randomUUID().toString()
    pending = Transfer(key, bookId, frame)
    main.let {
      it.removeCallbacks(expire)
      it.postDelayed(expire, 4000L)
    }
    return key
  }

  fun take(args: Bundle) = take(args.getString(PageArgs.BOOK), args.getString(EXTRA_FRAME))

  fun take(bookId: String?, frameKey: String?): Frame? {
    val item = pending ?: return null
    if (item.key != frameKey || item.id != bookId) {
      return null
    }
    pending = null
    main.removeCallbacks(expire)
    return item.frame
  }

  fun shelf(root: View, cover: BookCover, bounds: Rect): Shelf? {
    val background = capture(root, maxPixels) { root.draw(it) } ?: return null
    val front = coverImage(cover) ?: return null
    return Shelf(background, front, bounds, root.width, root.height)
  }

  fun coverImage(cover: BookCover) = capture(cover, 600_000) { cover.draw(it) }

  fun page(views: ReadingSurface, color: Int): Page? {
    val reader = views.reader
    if (!reader.pageReady || !reader.isLaidOut) {
      return null
    }
    val bounds = Rect(0, 0, reader.width, reader.height)
    views.offsetDescendantRectToMyCoords(reader, bounds)
    // Use the actual viewport, including insets, texture, highlights and footer, but omit the controls.
    return capture(views, maxPixels) { canvas ->
      canvas.drawColor(color)
      canvas.clipRect(bounds)
      canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
      reader.draw(canvas)
      if (views.warm.isVisible) {
        views.warm.draw(canvas)
      }
    }?.let { Page(it) }
  }

  private inline fun capture(view: View, maxPixels: Int, draw: (Canvas) -> Unit): Bitmap? {
    if (0 >= view.width || 0 >= view.height) {
      return null
    }
    val scale = sqrt(maxPixels.toDouble() / view.width / view.height).coerceAtMost(1.0)
    val width = (view.width * scale).roundToInt().coerceAtLeast(1)
    val height = (view.height * scale).roundToInt().coerceAtLeast(1)
    return try {
      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.scale(width.toFloat() / view.width, height.toFloat() / view.height)
      draw(canvas)
      bitmap
    } catch (x: Throwable) {
      // Animation is optional on low-memory devices or when a view requires a hardware canvas.
      if (x !is OutOfMemoryError && x !is IllegalArgumentException && x !is IllegalStateException) {
        throw x
      }
      null
    }
  }
}
