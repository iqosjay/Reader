package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.library.coverColor
import com.roy.android.reader.theme.Palette
import java.io.File
import java.io.InputStream
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal object ThemeImageColors {
  private const val MAX_SIDE = 160
  private const val MIN_CHROMA = 40
  private const val MIN_HUE_DISTANCE = 36f

  suspend fun fromImage(context: Context, uri: Uri): Pair<Int, Int>? =
    sample(context, false) { context.contentResolver.openInputStream(uri) }

  suspend fun fromRecentBook(repo: Repository): Pair<Int, Int>? = read {
    // During a cold start the shelf flow may still have its empty initial value.
    val books = repo.books.value.ifEmpty { repo.db.library().first() }
    val book = books.firstOrNull { !it.archived && 0 < it.updated } ?: return@read null
    fromCover(repo.app, book, repo.cover(book))
  }

  internal suspend fun fromCover(context: Context, book: Book, cover: File): Pair<Int, Int> {
    if (cover.isFile) {
      sample(context, true) { cover.inputStream() }?.let { return it }
    }
    // BookCover shows this generated tone underneath a missing or unreadable cover.
    val primary = book.coverColor(context)
    return primary to Palette.accent(context, primary)
  }

  private suspend fun read(block: suspend () -> Pair<Int, Int>?): Pair<Int, Int>? = withContext(Dispatchers.IO) {
    try {
      block()
    } catch (x: Throwable) {
      if (x is CancellationException || x is Error) {
        throw x
      }
      null
    }
  }

  private suspend fun sample(context: Context, cover: Boolean, open: () -> InputStream?): Pair<Int, Int>? = read {
    val options = BitmapFactory.Options().apply {
      this.inJustDecodeBounds = true
      this.inSampleSize = 1
    }
    open()?.use { BitmapFactory.decodeStream(it, null, options) }
    if (0 >= options.outWidth || 0 >= options.outHeight) {
      return@read null
    }
    val longest = maxOf(options.outWidth, options.outHeight)
    options.apply {
      this.inJustDecodeBounds = false
      this.inPreferredConfig = Bitmap.Config.ARGB_8888
      while (MAX_SIDE <= (longest - 1) / this.inSampleSize) {
        this.inSampleSize *= 2
      }
    }
    currentCoroutineContext().ensureActive()
    val image = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@read null
    try {
      currentCoroutineContext().ensureActive()
      extract(context, image, cover)
    } finally {
      image.recycle()
    }
  }

  private fun extract(context: Context, image: Bitmap, cover: Boolean): Pair<Int, Int>? {
    if (MAX_SIDE < maxOf(image.width, image.height)) {
      return null
    }
    // A cover displays only the centered 2:3 crop. Gallery images use the entire frame.
    val width = if (cover) { (image.height * 2 / 3).coerceIn(1, image.width) } else { image.width }
    val height = if (cover) { (image.width * 3 / 2).coerceIn(1, image.height) } else { image.height }
    val pixels = IntArray(width * height)
    image.getPixels(pixels, 0, width, (image.width - width) / 2, (image.height - height) / 2, width, height)

    // Group nearby colors in 3 bits per channel, retaining their full-precision mean.
    val bins = arrayOfNulls<Swatch>(512)
    var visible = 0
    for (pixel in pixels) {
      if (128 > Color.alpha(pixel)) {
        continue
      }
      ++visible
      val red = Color.red(pixel)
      val green = Color.green(pixel)
      val blue = Color.blue(pixel)
      val index = ((red shr 5) shl 6) or ((green shr 5) shl 3) or (blue shr 5)
      val bin = bins[index] ?: Swatch().also { bins[index] = it }
      bin.add(red, green, blue)
    }
    val swatches = bins.filterNotNull()
    val dominant = swatches.maxByOrNull { it.score } ?: return null
    val hsv = FloatArray(3)
    Color.colorToHSV(dominant.color, hsv)
    val hue = hsv[0]
    // Avoid JPEG speckles, gray borders and near-duplicates of the main hue.
    val secondary = swatches.asSequence().filter { candidate ->
      if (candidate === dominant || visible > candidate.count * 100 || MIN_CHROMA > candidate.chroma) {
        return@filter false
      }
      Color.colorToHSV(candidate.color, hsv)
      val distance = abs(hue - hsv[0])
      MIN_CHROMA > dominant.chroma || MIN_HUE_DISTANCE <= minOf(distance, 360f - distance)
    }.maxByOrNull { it.score }
    return dominant.color to (secondary?.color ?: Palette.accent(context, dominant.color))
  }

  private class Swatch {
    private var red = 0
    private var green = 0
    private var blue = 0
    var count = 0
      private set

    val color get() = Color.rgb(red / count, green / count, blue / count)
    val chroma get() = (maxOf(red, green, blue) - minOf(red, green, blue)) / count
    val score get() = count * (64 + chroma.coerceAtMost(96))

    fun add(r: Int, g: Int, b: Int) {
      red += r
      green += g
      blue += b
      ++count
    }
  }
}
