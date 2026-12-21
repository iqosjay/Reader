package com.roy.android.reader.modules.reading

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import com.roy.android.reader.common.util.Dimensions.dpf
import kotlin.math.abs
import kotlin.math.roundToInt

internal class BookOpeningView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : View(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val corner = 4.dpf
  private val start = RectF()
  private val page = RectF()
  private val paper = Paint(Paint.ANTI_ALIAS_FLAG)
  private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val textMatrix = Matrix()
  private val viewport = RectF()
  private val front = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
  private val shadow = Paint().apply {
    this.shader = LinearGradient(0f, 0f, 1f, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
  }
  private val projection = Matrix()
  private val source = FloatArray(8)
  private val target = FloatArray(8)
  private var radius = 0f
  private var edge = 0f
  private var lift = 0f

  init {
    isClickable = true
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(page.left.roundToInt(), page.top.roundToInt(), page.right.roundToInt(), page.bottom.roundToInt(), radius)
      }
    }
  }

  fun prepare(cover: Bitmap, bounds: Rect, color: Int, content: Bitmap) {
    start.set(bounds)
    paper.color = color
    projection.setScale(start.width() / cover.width, start.height() / cover.height)
    front.shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(projection) }
    viewport.set(0f, 0f, content.width.toFloat(), content.height.toFloat())
    text.shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    source[2] = start.width()
    source[4] = start.width()
    source[5] = start.height()
    source[7] = start.height()
  }

  fun render(fraction: Float, closing: Boolean = false) {
    val progress = OpeningMotion.expansion(fraction, closing)
    val remaining = 1f - progress
    page.set(start.left * remaining, start.top * remaining, start.right * remaining + width * progress, start.bottom * remaining + height * progress)
    text.shader?.let {
      textMatrix.setRectToRect(viewport, page, Matrix.ScaleToFit.FILL)
      it.setLocalMatrix(textMatrix)
    }
    edge = OpeningMotion.coverWidth(progress) * page.width()
    lift = OpeningMotion.lift(progress)
    radius = corner * remaining
    elevation = radius
    invalidateOutline()
    invalidate()
  }

  fun showShelf() {
    // The shelf snapshot already contains the cover and its shadow.
    page.setEmpty()
    elevation = 0f
    invalidateOutline()
    invalidate()
  }

  override fun onDraw(canvas: Canvas) {
    if (page.isEmpty) {
      return
    }
    // Keep the inside cover blank as it crosses the spine. Only the page carries the text.
    canvas.drawRoundRect(page, radius, radius, text)
    if (0f < lift) {
      canvas.save()
      canvas.clipRect(page)
      canvas.translate(page.left + edge.coerceAtLeast(0f), page.top)
      canvas.scale(page.width() * .24f, page.height())
      shadow.alpha = (84f * lift).roundToInt()
      canvas.drawRect(0f, 0f, 1f, 1f, shadow)
      canvas.restore()
    }
    // The projected quadrilateral degenerates to the spine when the cover is edge-on.
    if (1f > abs(edge) || (0f > edge && 0f >= page.left)) {
      return
    }

    // Project the original, cover-sized snapshot directly in window pixels. A rotated
    // full-screen ImageView can magnify the title past the camera on high-density displays.
    val outer = page.left + edge
    val rise = page.height() * .1f * lift
    target[0] = page.left
    target[1] = page.top
    target[2] = outer
    target[3] = page.top - rise
    target[4] = outer
    target[5] = page.bottom + rise
    target[6] = page.left
    target[7] = page.bottom
    if (projection.setPolyToPoly(source, 0, target, 0, 4)) {
      canvas.save()
      canvas.concat(projection)
      val face = if (0f < edge) {
        front
      } else {
        paper
      }
      canvas.drawRoundRect(0f, 0f, start.width(), start.height(), corner, corner, face)
      shade.alpha = (72f * lift).roundToInt()
      canvas.drawRoundRect(0f, 0f, start.width(), start.height(), corner, corner, shade)
      canvas.restore()
    }
  }
}
