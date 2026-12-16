package com.roy.android.reader.modules.reading

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.settings.readingStyle
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.repo
import com.roy.android.reader.widgets.BookCover
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal object OpeningMotion {
  const val DURATION = 670L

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

internal class BookOpening(private val host: AppCompatActivity, private val list: () -> RecyclerView) {
  private val container by lazy { host.window.findViewById<ViewGroup>(android.R.id.content) }
  private val closing = BookTransition(host)
  private val reader = host.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    val data = result.data ?: return@registerForActivityResult
    val frame = BookFrames.take(data) as? BookFrames.Page ?: return@registerForActivityResult
    val id = data.getStringExtra("book") ?: return@registerForActivityResult
    val style = host.repo.readingStyle(host.repo.options.value)
    if (Activity.RESULT_OK == result.resultCode && !host.isFinishing && !host.isDestroyed && canAnimate(host, style)) {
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
    if (closing.active || host.isFinishing || Lifecycle.State.RESUMED != host.lifecycle.currentState) {
      return
    }
    val intent = Intent(host, ReadingActivity::class.java).putExtra("book", id)
    val style = host.repo.readingStyle(host.repo.options.value)
    if (!canAnimate(host, style)) {
      host.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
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
      host.startActivity(intent)
      return
    }
    BookFrames.put(intent, frame)
    intent.putExtra(EXTRA_RETURN_TO_COVER, true)
    reader.launch(intent, ActivityOptionsCompat.makeCustomAnimation(host, 0, 0))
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
      if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
        return ValueAnimator.areAnimatorsEnabled()
      }
      return 0f < Settings.Global.getFloat(host.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
  }
}
