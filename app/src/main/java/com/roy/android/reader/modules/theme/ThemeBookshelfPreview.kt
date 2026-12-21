package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withScale
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.MenuDrawable
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.theme.Typography
import kotlin.math.roundToInt
import com.roy.android.reader.theme.R as ThemeR

/** A decorative, data-free miniature. The surrounding gallery item owns clicks and accessibility. */
internal class ThemeBookshelfPreview(
  context: Context,
  attrs: AttributeSet?,
  defStyleAttr: Int,
  defStyleRes: Int
) : View(context, attrs, defStyleAttr, defStyleRes) {
  constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private companion object {
    const val HEIGHT = 180
    const val PROGRESS = 68
  }

  private val shelf = context.getString(R.string.shelf)
  private val title = context.getString(R.string.next_page)
  private val initial = title.take(1)
  private val action = context.getString(R.string.continue_action)
  private val percent = context.getString(R.string.unit_percent, PROGRESS)
  private val search = context.getString(R.string.icon_search)
  private val add = context.getString(R.string.icon_add)
  private val shortcuts = listOf(
    context.getString(R.string.icon_history) to context.getString(R.string.short_history),
    context.getString(R.string.icon_notes) to context.getString(R.string.notes),
    context.getString(R.string.icon_stats) to context.getString(R.string.short_stats),
    context.getString(R.string.icon_folder) to context.getString(R.string.short_groups)
  )

  private val menu = MenuDrawable().apply { this.setBounds(10, 9, 28, 27) }
  private val cover = context.getDrawable(R.drawable.hills)?.mutate()?.apply { this.setBounds(16, 53, 60, 119) }
  private val mountains = context.getDrawable(R.drawable.ink_mountains)?.mutate()
  private val outline = Path()
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.typeface = Typography.regular(context)
    this.textAlign = Paint.Align.CENTER
    this.textSize = 12f
  }
  private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.typeface = ResourcesCompat.getFont(context, ThemeR.font.material_icons)
    this.textAlign = Paint.Align.CENTER
    this.textSize = 20f
  }
  private val actionWidth = text.measureText(action) + 20f
  private var palette: Palette? = null
  private var paper = Color.WHITE

  init {
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }

  fun bind(colors: Palette) {
    palette = colors
    menu.iconColor = colors.onBrand
    mountains?.alpha = if (colors.dark) { 128 } else { 255 }
    paper = if (colors.eink) {
      colors.surface
    } else {
      ColorUtils.blendARGB(colors.surface, 0xffecd5a6.toInt(), if (colors.dark) { .06f } else { .22f })
    }
    invalidate()
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val measured = resolveSize(320.dpi, widthMeasureSpec)
    // Scale the entire illustration together when two gallery columns leave little room.
    val preferredHeight = minOf(HEIGHT.dpi, (measured * HEIGHT / maxOf(224f, actionWidth + 88f)).roundToInt())
    setMeasuredDimension(measured, resolveSize(preferredHeight, heightMeasureSpec))
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    if (0 < h) {
      val right = w.toFloat() * HEIGHT / h
      outline.rewind()
      outline.addRoundRect(0f, 0f, right, HEIGHT.toFloat(), 8f, 8f, Path.Direction.CW)
      val edge = right.roundToInt() - 8
      mountains?.setBounds(edge - 184, 44, edge, 128)
    }
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val colors = palette ?: return
    if (0 >= height || 0 >= width) {
      return
    }
    val scale = height.toFloat() / HEIGHT
    val right = width / scale
    canvas.withScale(scale, scale) {
      withClip(outline) {
        drawColor(colors.background)
        drawRect(0f, 0f, right, 38f, fill(0x18000000))
        drawRect(0f, 0f, right, 36f, fill(colors.brand))
        menu.draw(this)
        label(shelf, 40f, 18f, 14f, colors.onBrand)
        glyph(search, right - 20f, 18f, colors.onBrand)
        drawCard(right, colors)
        val spacing = (right - 60f) / shortcuts.size
        shortcuts.forEachIndexed { index, (symbol, name) ->
          val x = 6f + (index + .5f) * spacing
          glyph(symbol, x, 148f, colors.actionIcon)
          label(name, x, 166f, 10f, colors.text, center = true)
        }
        drawCircle(right - 26f, 156f, 18f, fill(0x22000000))
        drawCircle(right - 26f, 154f, 18f, fill(colors.action))
        glyph(add, right - 26f, 154f, colors.onAction)
      }
      paint.run {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = ColorUtils.setAlphaComponent(colors.text, 42)
      }
      drawRoundRect(.5f, .5f, right - .5f, HEIGHT - .5f, 8f, 8f, paint)
    }
  }

  private fun Canvas.drawCard(right: Float, colors: Palette) {
    drawRoundRect(8f, 46f, right - 8f, 130f, 6f, 6f, fill(0x14000000))
    drawRoundRect(8f, 44f, right - 8f, 128f, 6f, 6f, fill(paper))
    if (!colors.eink) {
      mountains?.draw(this)
    }
    drawRoundRect(16f, 53f, 60f, 119f, 2f, 2f, fill(if (colors.eink) { Color.BLACK } else { 0xff689f38.toInt() }))
    if (!colors.eink) {
      cover?.draw(this)
    }
    drawRect(16f, 54f, 18f, 118f, fill(0x20000000))
    label(initial, 38f, 86f, 14f, if (colors.eink) { Color.WHITE } else { Color.BLACK }, center = true, bold = true)
    label(title, 72f, 61f, 14f, colors.text, bold = true)
    val track = minOf(116f, right - 124f)
    drawRect(72f, 79f, 72f + track, 82f, fill(ColorUtils.setAlphaComponent(colors.text, 40)))
    drawRect(72f, 79f, 72f + track * PROGRESS / 100f, 82f, fill(colors.ink))
    label(percent, 80f + track, 80f, 10f, colors.muted)
    drawRoundRect(72f, 94f, 72f + actionWidth, 118f, 3f, 3f, fill(colors.brand))
    label(action, 72f + actionWidth / 2f, 106f, 12f, colors.onBrand, center = true)
  }

  private fun fill(color: Int) = paint.apply {
    this.style = Paint.Style.FILL
    this.color = color
  }

  private fun Canvas.label(value: String, x: Float, y: Float, size: Float, color: Int, center: Boolean = false, bold: Boolean = false) {
    text.run {
      textSize = size
      isFakeBoldText = bold
      textAlign = if (center) { Paint.Align.CENTER } else { Paint.Align.LEFT }
      this.color = color
    }
    drawText(value, x, y - (text.ascent() + text.descent()) / 2f, text)
  }

  private fun Canvas.glyph(value: String, x: Float, y: Float, color: Int) {
    icon.color = color
    drawText(value, x, y - (icon.ascent() + icon.descent()) / 2f, icon)
  }
}
