package com.roy.android.reader.modules.reading

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.modules.settings.EYE_CARE_TINT
import com.roy.android.reader.parser.Chapter
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.PaperTexture
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullscreenPaperTest {
  private val insets = Rect(40, 96, 24, 80)
  private val style = ReadingStyle(mode = Mode.COVER, paper = Color.WHITE, indent = 0, duration = 0)
  private val novel = object : Novel {
    override val chapters = List(2) { Chapter("Chapter ${it + 1}", 0L, 9, 9, "") }
    override fun read(index: Int) = Section("Page text", emptyList())
    override fun link(target: String) = null
    override fun image(key: String) = null
  }

  private suspend fun CoroutineScope.withReader(
    edges: Rect,
    options: ReadingStyle = style,
    landscape: Boolean = false,
    book: Novel = novel,
    check: (ReaderView, Bitmap) -> Unit
  ) {
    val ready = CompletableDeferred<Unit>()
    val contentWidth = if (landscape) { 960 } else { 640 }
    val contentHeight = if (landscape) { 640 } else { 960 }
    val reader = ReaderView(InstrumentationRegistry.getInstrumentation().targetContext).apply {
      this.setPadding(edges.left, edges.top, edges.right, edges.bottom)
      this.layout(0, 0, contentWidth + this.paddingLeft + this.paddingRight, contentHeight + this.paddingTop + this.paddingBottom)
      this.onLocation = { ready.complete(Unit) }
    }
    val frame = Bitmap.createBitmap(reader.width, reader.height, Bitmap.Config.ARGB_8888)
    try {
      reader.bind(this, book, Position(), options)
      withTimeout(5.seconds) { ready.await() }
      reader.draw(Canvas(frame))
      check(reader, frame)
    } finally {
      reader.close()
      frame.recycle()
    }
  }

  @Test
  fun upwardSwipeAtTheLeftEdgeScrollsTheText() = runBlocking(Dispatchers.Main) {
    val longBook = object : Novel by novel {
      override val chapters = List(80) { novel.chapters.first() }
    }
    withReader(insets, style.copy(mode = Mode.SCROLL), book = longBook) { reader, _ ->
      val down = SystemClock.uptimeMillis()
      fun touch(action: Int, y: Float) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, insets.left + 8f, y, 0)
        try {
          assertTrue(reader.dispatchTouchEvent(event))
        } finally {
          event.recycle()
        }
      }
      touch(MotionEvent.ACTION_DOWN, reader.height * .8f)
      touch(MotionEvent.ACTION_MOVE, reader.height * .2f)
      assertTrue("Left edge consumed the scroll", Position() != reader.location)
      touch(MotionEvent.ACTION_UP, reader.height * .2f)
    }
  }

  @Test
  fun insetsPreserveTheChapterBodyAndProgressPositions() = runBlocking(Dispatchers.Main) {
    // Compare the left side only so a minute change in the footer clock cannot affect the result.
    val reference = IntArray(240 * 960)
    withReader(Rect()) { _, frame ->
      frame.getPixels(reference, 0, 240, 0, 0, 240, 960)
      assertTrue(reference.any { Color.WHITE != it })
    }
    withReader(insets) { _, frame ->
      val actual = IntArray(reference.size)
      frame.getPixels(actual, 0, 240, insets.left, insets.top, 240, 960)
      assertArrayEquals(reference, actual)
    }
  }

  @Test
  fun spreadSpineStaysAtTheWindowCenterWithAsymmetricInsets() = runBlocking(Dispatchers.Main) {
    // An odd window width puts the spine exactly at the center of a single pixel.
    val edges = Rect(121, 48, 8, 24)
    val modes = listOf(Mode.CURL, Mode.ARC, Mode.SLIDE, Mode.COVER, Mode.INSTANT)
    val variants = modes.map { style.copy(mode = it) } + style.copy(eink = true) + style.copy(paper = Color.BLACK)
    for (options in variants) {
      withReader(edges, options.copy(ink = options.paper), landscape = true) { reader, frame ->
        val center = frame.width / 2
        val radius = 12.dpf + .5f
        val row = IntArray(frame.width)
        frame.getPixels(row, 0, frame.width, 0, frame.height / 2, frame.width, 1)
        val left = row.indexOfFirst { options.paper != it }
        val right = row.indexOfLast { options.paper != it }
        assertTrue("Missing spine in ${options.mode}", left in 0 until center && right > center)
        assertTrue("Spine outside gutter in ${options.mode}", center - left <= radius && right - center <= radius)
        if (Color.WHITE == options.paper) {
          assertEquals("Off-center fold in ${options.mode}", row.minOf { Color.red(it) }, Color.red(row[center]))
        }
      }
    }
  }

  @Test
  fun singlePageAndScrollingLayoutsHaveNoSpine() = runBlocking(Dispatchers.Main) {
    val white = style.copy(ink = Color.WHITE)
    val check = { _: ReaderView, frame: Bitmap ->
      val row = IntArray(frame.width)
      frame.getPixels(row, 0, frame.width, 0, frame.height / 2, frame.width, 1)
      assertTrue("Unexpected spine", row.all { Color.WHITE == it })
    }
    withReader(insets, white, check = check)
    withReader(insets, white.copy(spread = false), landscape = true, check = check)
    withReader(insets, white.copy(mode = Mode.SCROLL), landscape = true, check = check)
  }

  @Test
  fun parchmentGrainReachesBothSystemBarRegions() = runBlocking(Dispatchers.Main) {
    val parchment = PaperTexture.Bundled(R.drawable.paper_parchment)
    withReader(insets, style.copy(texture = parchment)) { _, frame ->
      val row = IntArray(frame.width)
      for (y in listOf(1, frame.height - 2)) {
        frame.getPixels(row, 0, frame.width, 0, y, frame.width, 1)
        assertTrue("Missing parchment grain at y=$y", row.any { row.first() != it })
      }
    }
  }

  @Test
  fun panelsMatchTheSameWindowCropDuringSlidesAndRotation() = runBlocking(Dispatchers.Main) {
    val parchment = style.copy(texture = PaperTexture.Bundled(R.drawable.paper_parchment))
    for (landscape in listOf(false, true)) {
      val edges = if (landscape) { Rect(96, 48, 80, 0) } else { Rect(0, 100, 0, 48) }
      withReader(edges, parchment, landscape) { reader, frame ->
        val panel = View(reader.context)
        val expected = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        try {
          val reference = Canvas(expected)
          for (warm in listOf(false, true)) {
            reference.drawColor(parchment.paper)
            reader.drawPaperTexture(reference)
            if (warm) {
              reference.drawColor(EYE_CARE_TINT)
            }
            for (top in listOf(true, false)) {
              val height = if (top) { 160 + edges.top } else { 280 + edges.bottom }
              val start = if (top) { 0 } else { frame.height - height }
              panel.layout(0, start, frame.width, start + height)
              val paper = PanelPaperDrawable(reader, panel, parchment.paper, warm)
              paper.setBounds(0, 0, frame.width, height)
              for (shift in listOf(0, if (top) { -71 } else { 83 })) {
                panel.translationY = shift.toFloat()
                val target = Canvas(frame)
                target.drawColor(Color.MAGENTA)
                target.translate(panel.x, panel.y)
                paper.draw(target)
                val first = maxOf(0, start + shift)
                val last = minOf(frame.height, start + shift + height) - 1
                for (y in listOf(first, (first + last) / 2, last)) {
                  for (x in 0 until frame.width step 13) {
                    assertEquals("Paper crop at ($x, $y)", expected.getPixel(x, y), frame.getPixel(x, y))
                  }
                }
                assertEquals(Color.MAGENTA, frame.getPixel(0, if (top) { last + 1 } else { first - 1 }))
              }
            }
          }
        } finally {
          expected.recycle()
        }
      }
    }
  }

  @Test
  fun arcBendsOnlyTheMovingSheet() = runBlocking(Dispatchers.Main) {
    val parchment = PaperTexture.Bundled(R.drawable.paper_parchment)
    withReader(insets, style.copy(mode = Mode.ARC, texture = parchment)) { reader, frame ->
      val flat = IntArray(frame.width)
      frame.getPixels(flat, 0, frame.width, 0, 1, frame.width, 1)
      reader.dragHalfPage(frame, forward = true, cancel = true) {
        val edge = frame.width / 2
        // A flat cover would translate this row unchanged by exactly half a page.
        assertTrue((0 until edge / 2).any { flat[it + edge] != frame.getPixel(it, 1) })
        for (x in frame.width * 3 / 4 until frame.width) {
          assertEquals(flat[x], frame.getPixel(x, 1))
        }
      }
      val restored = IntArray(frame.width)
      frame.getPixels(restored, 0, frame.width, 0, 1, frame.width, 1)
      assertArrayEquals(flat, restored)
    }
  }

  @Test
  fun coverTurnsAcrossBothSystemBarRegions() = verifyTurns(Mode.COVER)

  @Test
  fun arcTurnsAcrossBothSystemBarRegions() = verifyTurns(Mode.ARC)

  private fun verifyTurns(mode: Mode) = runBlocking(Dispatchers.Main) {
    withReader(insets, style.copy(mode = mode)) { reader, frame ->
      reader.run {
        dragHalfPage(frame, forward = true, cancel = true)
        assertEquals(Position(), location)
        dragHalfPage(frame, forward = true)
        val next = location
        assertTrue(Position() != next)
        dragHalfPage(frame, forward = false, cancel = true)
        assertEquals(next, location)
        dragHalfPage(frame, forward = false)
        assertEquals(Position(), location)
      }
    }
  }

  private fun ReaderView.dragHalfPage(frame: Bitmap, forward: Boolean, cancel: Boolean = false, duringDrag: (() -> Unit)? = null) {
    val down = SystemClock.uptimeMillis()
    fun touch(action: Int, x: Float) {
      val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, height * .5f, 0)
      try {
        assertTrue(dispatchTouchEvent(event))
      } finally {
        event.recycle()
      }
    }

    val from = width * if (forward) { .75f } else { .25f }
    val to = width - from
    val edge = width / 2
    val rows = listOf(1, height - 2)
    val resting = rows.map { frame.getPixel(edge, it) }
    touch(MotionEvent.ACTION_DOWN, from)
    touch(MotionEvent.ACTION_MOVE, to)
    draw(Canvas(frame))
    rows.forEachIndexed { index, y ->
      val shadow = (edge - 4..edge + 4).any { x -> resting[index] != frame.getPixel(x, y) }
      assertTrue("Missing shadow at y=$y", shadow)
    }
    duringDrag?.invoke()
    touch(if (cancel) { MotionEvent.ACTION_CANCEL } else { MotionEvent.ACTION_UP }, to)
    draw(Canvas(frame))
    assertEquals(resting, rows.map { frame.getPixel(edge, it) })
  }
}
