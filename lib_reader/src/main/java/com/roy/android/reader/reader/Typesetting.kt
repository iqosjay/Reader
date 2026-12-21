package com.roy.android.reader.reader

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.icu.text.BreakIterator
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.ImageSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Section
import com.roy.android.reader.parser.Style
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.theme.Typography
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// Ordinals are saved in reading preferences.
enum class Mode { CURL, COVER, SLIDE, SCROLL, INSTANT, ARC }

sealed interface PaperTexture {
  data class Imported(val file: File) : PaperTexture
  data class Bundled(@get:DrawableRes val resource: Int) : PaperTexture
}

data class ReadingStyle(
  val mode: Mode = Mode.COVER,
  val font: File? = null,
  val paper: Int = 0xfff7f2e7.toInt(),
  val ink: Int = DEFAULT_INK,
  val texture: PaperTexture? = null,
  val size: Int = 20,
  val titleSize: Int = DEFAULT_TITLE_SIZE,
  val letter: Int = 0,
  val leading: Int = 8,
  val paragraph: Int = 8,
  val indent: Int = 2,
  val left: Int = 24,
  val right: Int = 24,
  val top: Int = 32,
  val bottom: Int = 32,
  val justify: Boolean = true,
  val spread: Boolean = true,
  val duration: Int = 280,
  val conversion: Int = 0,
  val rules: String = "",
  val highlights: List<Highlight> = emptyList(),
  val eink: Boolean = false
) {
  companion object {
    val DEFAULT_INK = 0xff302f29.toInt()
    const val DEFAULT_TITLE_SIZE = 30
  }
}

data class Highlight(val chapter: Int, val start: Int, val end: Int, val color: Int)
data class Selection(val start: Position, val end: Int, val text: String)

fun sampled(file: File, width: Int, height: Int): android.graphics.Bitmap? {
  if (!file.isFile) {
    return null
  }
  val config = BitmapFactory.Options().apply {
    this.inJustDecodeBounds = true
    this.inSampleSize = 1
  }
  BitmapFactory.decodeFile(file.path, config)
  config.apply {
    this.inJustDecodeBounds = false
    while (this.outWidth / this.inSampleSize > width * 2 || this.outHeight / this.inSampleSize > height * 2) {
      this.inSampleSize *= 2
    }
  }
  return BitmapFactory.decodeFile(file.path, config)
}

class TextTransform(context: Context, mode: Int, rules: String) {
  private companion object {
    const val RULE_SEPARATOR = "=>"
    const val SIMPLIFIED_TO_TRADITIONAL = "STCharacters.txt"
    const val TRADITIONAL_TO_SIMPLIFIED = "TSCharacters.txt"
  }

  private val dictionary = mutableMapOf<Char, Char>()
  private val replacements = rules.lineSequence().mapNotNull { line ->
    val key = line.substringBefore(RULE_SEPARATOR)
    if (key.isBlank()) {
      null
    } else {
      key to line.substringAfter(RULE_SEPARATOR, "")
    }
  }.toList()

  init {
    if (0 != mode) {
      val name = if (1 == mode) {
        SIMPLIFIED_TO_TRADITIONAL
      } else {
        TRADITIONAL_TO_SIMPLIFIED
      }
      context.assets.open(name).bufferedReader().useLines { lines ->
        for (line in lines) {
          if (3 <= line.length && '\t' == line[1] && !line[2].isSurrogate()) {
            dictionary[line[0]] = line[2]
          }
        }
      }
    }
  }

  // Keep offsets in the original book even when a rule changes the displayed length.
  fun apply(text: String): Pair<String, IntArray> {
    val result = StringBuilder()
    val map = IntArray(text.length + 1)
    var i = 0
    while (i < text.length) {
      val match = replacements.firstOrNull { text.startsWith(it.first, i) }
      if (null == match) {
        map[i] = result.length
        result.append(dictionary[text[i]] ?: text[i])
        ++i
      } else {
        repeat(match.first.length) {
          map[i] = result.length
          ++i
        }
        result.append(match.second)
      }
    }
    map[text.length] = result.length
    return result.toString() to map
  }
}

internal class ParagraphGap(private val extra: Int) : LineHeightSpan {
  override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int, fm: Paint.FontMetricsInt) {
    if (0 < end && '\n' == text[end - 1]) {
      fm.let {
        it.descent += extra
        it.bottom += extra
      }
    }
  }
}

private class HeadingGap(private val lines: IntRange, private val before: Int, private val after: Int) : LineHeightSpan {
  override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int, fm: Paint.FontMetricsInt) {
    // Only the outer lines get padding when a long title wraps.
    if (lines.first == start) {
      fm.let {
        it.ascent -= before
        it.top -= before
      }
    }
    if (lines.last + 1 == end && end < text.length) {
      fm.let {
        it.descent += after
        it.bottom += after
      }
    }
  }
}

internal class Typesetting(
  private val context: Context,
  private val book: Novel,
  private val style: ReadingStyle,
  private val width: Int,
  private val height: Int
) {
  private val transform = TextTransform(context, style.conversion, style.rules)
  private fun sp(size: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size.toFloat(), context.resources.displayMetrics)

  private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).also { paint ->
    paint.textSize = sp(style.size)
    paint.typeface = style.font?.takeIf { it.isFile }?.let { Typeface.createFromFile(it) } ?: Typography.regular(context)
    paint.color = style.ink
    paint.letterSpacing = style.letter / 100f
  }
  // Font scaling can be nonlinear, so convert the two sp values independently.
  private val headingScale = sp(style.titleSize) / paint.textSize
  private val headingInk = ColorUtils.blendARGB(style.ink, Palette.contrast(style.paper), .24f)
  private val lineSpacing = style.leading.dpf
  // Keep truncation here because a single pixel can move a line to the next page.
  private val headingTop = min(32.dpf.toInt(), height / 12)
  private val paragraphGap = style.paragraph.dpf.toInt()
  private val headingBottom = max(paragraphGap, min(24.dpf.toInt(), height / 14))
  private val indent = min((style.indent * paint.textSize).toInt(), width / 3)
  private val cache = object : LinkedHashMap<Int, List<Sheet>>(5, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<Sheet>>?) = 4 < size
  }

  fun window(position: Position, scrolling: Boolean): Window {
    val index = position.chapter.coerceIn(book.chapters.indices)
    val pages = pages(index)
    val i = pages.indexOfLast { it.start.offset <= position.offset }.coerceAtLeast(0)
    val before = pages.subList((i - 2).coerceAtLeast(0), i).toMutableList()
    val after = pages.subList(i + 1, pages.size).take(4).toMutableList()
    var previous = index - 1
    while (2 > before.size && 0 <= previous) {
      before.addAll(0, pages(previous).takeLast(2 - before.size))
      --previous
    }
    // A viewport can contain more than four unusually short chapters in scroll mode.
    val coverage = if (scrolling) { height } else { 0 }
    var covered = after.sumOf { it.height }
    var next = index + 1
    while ((4 > after.size || coverage > covered) && next < book.chapters.size) {
      for (sheet in pages(next)) {
        after.add(sheet)
        covered += sheet.height
        if (4 <= after.size && coverage <= covered) {
          break
        }
      }
      ++next
    }
    return Window(before, pages[i], after)
  }

  private fun pages(index: Int) = cache.getOrPut(index) {
    val source = book.read(index)
    val (transformed, offsets) = transform.apply(source.text)
    val (content, headings) = source.typesetHeadings(book.chapters[index].title, transformed, offsets)
    val text = SpannableStringBuilder(content.ifEmpty { " " })
    fun span(item: Any, start: Int = 0, end: Int = text.length) {
      if (start < end && 0 <= start && end <= text.length) {
        text.setSpan(item, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
      }
    }
    fun body(start: Int, end: Int) {
      if (0 < indent) {
        span(LeadingMarginSpan.Standard(indent, 0), start, end)
      }
      span(ParagraphGap(paragraphGap), start, end)
    }
    // A leading margin on the title would shift its visual center by half the indent.
    var bodyStart = 0
    for (range in headings) {
      val start = range.first
      val end = range.last + 1
      body(bodyStart, start)
      span(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), start, end)
      span(HeadingGap(range, headingTop, headingBottom), start, end)
      span(ForegroundColorSpan(headingInk), start, end)
      span(StyleSpan(Typeface.BOLD), start, end)
      span(RelativeSizeSpan(headingScale), start, end)
      bodyStart = end
    }
    body(bodyStart, text.length)
    var imageBudget = 2_000_000
    for (styleRange in source.styles) {
      val start = offsets[styleRange.start]
      val end = offsets[styleRange.end]
      when (styleRange.type) {
        Style.BOLD                  -> span(StyleSpan(Typeface.BOLD), start, end)
        Style.ITALIC                -> span(StyleSpan(Typeface.ITALIC), start, end)
        Style.UNDERLINE, Style.LINK -> span(UnderlineSpan(), start, end)
        Style.IMAGE                 -> {
          val file = book.image(styleRange.value) ?: continue
          if (0 < imageBudget) {
            val bitmap = sampled(file, min(width, 640), min(height, 800)) ?: continue
            val image = BitmapDrawable(context.resources, bitmap)
            val scale = min((width * .65f) / bitmap.width, (height * .75f) / bitmap.height)
            image.setBounds(0, 0, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt())
            span(ImageSpan(image), start, end)
            imageBudget -= bitmap.width * bitmap.height
          }
        }
      }
    }
    for (mark in style.highlights) {
      if (index == mark.chapter && mark.start in offsets.indices && mark.end in offsets.indices) {
        span(BackgroundColorSpan(mark.color), offsets[mark.start], offsets[mark.end])
      }
    }
    val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
      .setIncludePad(false)
      .setLineSpacing(lineSpacing, 1f)
      .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
      .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
    if (26 <= Build.VERSION.SDK_INT && style.justify) {
      builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
    }
    val layout = builder.build()
    val pages = mutableListOf<Sheet>()
    var first = 0
    while (first < layout.lineCount) {
      val top = layout.getLineTop(first)
      var last = first
      while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - top <= height) {
        ++last
      }
      val start = layout.getLineStart(first)
      if (start < text.length) {
        val offset = if (0 == start) { 0 } else { original(offsets, start) }
        pages.add(Sheet(Position(index, offset), source, offsets, layout, top, layout.getLineBottom(last) - top))
      }
      first = last + 1
    }
    pages
  }
}

private fun original(map: IntArray, value: Int): Int {
  var low = 0
  var high = map.lastIndex
  while (low < high) {
    val middle = (low + high + 1) / 2
    if (map[middle] <= value) {
      low = middle
    } else {
      high = middle - 1
    }
  }
  return low
}

internal data class Window(val before: List<Sheet>, val page: Sheet, val after: List<Sheet>) {
  val contentHeight = page.height + after.sumOf { it.height }
}

internal class Sheet(
  val start: Position,
  val source: Section,
  val offsets: IntArray,
  private val layout: StaticLayout,
  private val top: Int,
  val height: Int
) {
  private val selectionLayout by lazy(LazyThreadSafetyMode.NONE) { SelectionLayout(layout, top, height) }
  private val characters by lazy(LazyThreadSafetyMode.NONE) {
    BreakIterator.getCharacterInstance().also { it.setText(source.text) }
  }

  val lastLine get() = top + height >= layout.height ||
    layout.getLineStart(layout.getLineForVertical(top + height)) == layout.text.length

  fun draw(canvas: Canvas, left: Float, y: Float, selection: Selection?, selectionColor: Int = 0x6081baff) {
    canvas.let { target ->
      target.save()
      target.translate(left, y)
      target.clipRect(0, 0, layout.width, height)
      target.translate(0f, -top.toFloat())
      layout.draw(target)
      // A saved highlight is itself drawn by the layout. Keep the active tint visible above it.
      if (null != selection && prepareSelection(selection)) {
        target.translate(0f, top.toFloat())
        selectionLayout.draw(target, selectionColor)
      }
      target.restore()
    }
  }

  fun characterAt(x: Float, y: Float): IntRange? {
    val display = selectionLayout.characterAt(x, y) ?: return null
    val index = original(offsets, display)
    if (index >= source.text.length) {
      return null
    }
    // A hit on the right half of an emoji may address its trailing surrogate.
    val end = characters.following(index)
    return characters.previous() until end
  }

  fun selectionEndAt(x: Float, y: Float, start: Boolean): Int {
    val display = selectionLayout.caretAt(x, y)
    val index = original(offsets, display)
    if (index == source.text.length || (characters.isBoundary(index) && (start || offsets[index] == display))) {
      return index
    }
    return if (start) { characters.preceding(index) } else { characters.following(index) }
  }

  private fun prepareSelection(selection: Selection): Boolean {
    if (selection.start.chapter != start.chapter || selection.start.offset !in offsets.indices || selection.end !in offsets.indices) {
      return false
    }
    return selectionLayout.prepare(offsets[selection.start.offset], offsets[selection.end])
  }

  fun selectionBounds(selection: Selection, first: RectF, last: RectF): Boolean {
    if (!prepareSelection(selection)) {
      return false
    }
    first.set(selectionLayout.first)
    last.set(selectionLayout.last)
    return true
  }

  fun y(offset: Int): Int = layout.getLineTop(layout.getLineForOffset(offsets[offset.coerceIn(offsets.indices)])) - top

  fun lineStart(y: Float): Int {
    val line = layout.getLineForVertical(top + y.toInt())
    return original(offsets, layout.getLineStart(line))
  }

  fun lineEnd(bottom: Float): Int {
    // At an exact line boundary the next line is still outside the viewport.
    val line = layout.getLineForVertical(top + ceil(bottom).toInt() - 1)
    val end = layout.getLineEnd(line)
    return if (layout.text.length == end) { source.text.length } else { original(offsets, end) }
  }

  fun at(x: Float, y: Float): Int {
    val line = layout.getLineForVertical(top + y.toInt())
    return original(offsets, layout.getOffsetForHorizontal(line, x))
  }
}
