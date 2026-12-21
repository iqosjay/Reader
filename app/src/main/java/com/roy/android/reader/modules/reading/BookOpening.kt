package com.roy.android.reader.modules.reading

import android.app.Activity
import android.graphics.Rect
import android.os.Bundle
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.settings.readingStyle
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.widgets.BookCover
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

internal object OpeningMotion {
  const val DURATION = 670L

  fun returnDuration(fraction: Float) = (DURATION * fraction.coerceIn(0f, 1f)).roundToLong()

  fun returnFraction(from: Float, elapsed: Float) = from * (1f - elapsed)

  fun expansion(fraction: Float, closing: Boolean = false): Float {
    val time = if (closing) {
      1f - fraction
    } else {
      fraction
    }
    return .5f - .5f * cos(PI * time.coerceIn(0f, 1f)).toFloat()
  }

  // Negative widths expose the inside of the cover, never a mirrored book title.
  fun coverWidth(progress: Float) = cos(PI * progress).toFloat()

  fun lift(progress: Float) = sin(PI * progress).toFloat()
}

internal class BookOpening(private val page: BaseActivity<*, *>, private val list: () -> RecyclerView) {
  private val container by lazy { page.host.window.findViewById<ViewGroup>(android.R.id.content) }
  private val closing by lazy { BookTransition(page) }

  fun onPageResult(result: Any) {
    val data = result as? Bundle ?: return
    val frame = BookFrames.take(data) as? BookFrames.Page ?: return
    val id = data.getString("book") ?: return
    val style = page.repo.readingStyle(page.repo.options.value)
    if (page.isResumed && !page.isFinishing && canAnimate(page.host, style)) {
      closing.play(frame) { overlay ->
        // Progress updates can recycle the header while the reader is open.
        val cover = header(id) ?: return@play false
        if (!cover.readyForSnapshot) {
          return@play false
        }
        val bounds = Rect()
        if (!sourceBounds(cover, bounds)) {
          return@play false
        }
        val image = BookFrames.coverImage(cover)
        if (null == image) {
          closing.cancel()
          return@play false
        }
        overlay.prepare(image, bounds, style.paper, frame.image)
        true
      }
    }
  }

  fun open(id: String) {
    if (closing.active || page.isFinishing || !page.isResumed) {
      return
    }
    val args = bookArgs(id)
    val style = page.repo.readingStyle(page.repo.options.value)
    if (!canAnimate(page.host, style)) {
      args.putBoolean(EXTRA_RETURN_TO_COVER, true)
      page.push(ReadingActivity::class.java, args, animated = false)
      return
    }
    val bounds = Rect()
    val cover = header(id)
    val frame = if (null != cover && sourceBounds(cover, bounds)) {
      BookFrames.shelf(container, cover, bounds)
    } else {
      null
    }
    if (null == frame) {
      page.push(ReadingActivity::class.java, args)
      return
    }
    BookFrames.put(args, frame)
    args.putBoolean(EXTRA_RETURN_TO_COVER, true)
    if (!page.push(ReadingActivity::class.java, args, animated = false)) {
      BookFrames.take(args)
    }
  }

  fun cancel() = closing.cancel()

  private fun header(id: String): BookCover? {
    // The shelf can show the same book again in a regular row.
    val holder = list().findViewHolderForAdapterPosition(0) as? RowAdapter.Holder
    return holder?.cover?.takeIf { it.represents(id) }
  }

  private fun sourceBounds(cover: BookCover, bounds: Rect): Boolean {
    if (!cover.isAttachedToWindow || !cover.isShown || !cover.isLaidOut || !cover.isHardwareAccelerated ||
      0 >= cover.width || 0 >= cover.height || 0 >= cover.alpha ||
      !cover.getLocalVisibleRect(bounds) || bounds.width() != cover.width || bounds.height() != cover.height) {
      return false
    }
    val location = IntArray(2)
    cover.getLocationInWindow(location)
    bounds.offsetTo(location[0], location[1])
    container.getLocationInWindow(location)
    bounds.offset(-location[0], -location[1])
    return 0 <= bounds.left && 0 <= bounds.top && bounds.right <= container.width && bounds.bottom <= container.height
  }

  companion object {
    const val EXTRA_RETURN_TO_COVER = "return_to_cover"

    fun canAnimate(host: Activity, style: ReadingStyle): Boolean {
      if (style.eink || Mode.INSTANT == style.mode || 0 == style.duration) {
        return false
      }
      return ReaderMotion.enabled(host)
    }
  }
}
