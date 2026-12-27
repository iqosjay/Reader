package com.roy.android.reader.reader

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.OverScroller
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.parser.Style
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private data class PageArea(val layout: PageLayout, val left: Float, val right: Float, val columnWidth: Int)
private data class LayoutRequest(val area: PageArea, val jump: Boolean, val animate: Boolean = false)
private data class ModeFrame(val area: PageArea, val data: Window, val scroll: Float, val engine: Typesetting?)

class ReaderView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : View(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private var settings = ReadingStyle()
  private var source: Novel? = null
  private var scope: CoroutineScope? = null
  private var engine: Typesetting? = null
  private var load: Job? = null
  private val layoutLock = Mutex()
  private var window: Window? = null
  private var bookmarks = BookmarkIndex(emptyList())
  private var bookmarked: Boolean? = null
  var visibleBookmark: Position? = null
    private set
  private var paper: Bitmap? = null
  private val paperMatrix = Matrix()
  private val paperPaint = Paint(Paint.FILTER_BITMAP_FLAG)
  private val viewport = Rect()
  private var area = PageArea(PageLayout(false, 1), 0f, 0f, 1)
  private var pendingLayout: LayoutRequest? = null
  private var previousMode: ModeFrame? = null
  private var modeFraction = 0f
  private val columns get() = area.layout.columns
  private val scrolling get() = area.layout.scrolling
  private val columnWidth get() = area.columnWidth
  private var pageHeight = 1
  private val x0 get() = area.left
  private val x1 get() = area.right
  private var y0 = 0f
  private var scroll = 0f
  private var drag = 0f
  private val cornerTargetSize = 48.dpf
  private val minimumGrip = 24.dpf
  private val flingThreshold = 500.dpf
  private val cornerRenderer = CornerRenderer()
  private var arcRenderer: ArcRenderer? = null
  private var pendingCorner: PageCorner? = null
  private var cornerFold: CornerFold? = null
  private var gripX = 0f
  private var velocityX = 0f
  private var tracking = false
  private var dragDirection = 0
  private var vertical = false
  private var selection: TextSelection? = null
  val textSelection get() = selection?.value
  private var animation: ValueAnimator? = null
  private val scroller = OverScroller(context)
  private val decoration = PageDecoration(context)
  private val preview = PageDecoration(context)
  private var previewPosition: Position? = null
  private val pageClock = PageClock()
  private var autoMode: AutoMode? = null
  private var autoSeconds = 20
  private var autoPaused = false
  private var visibleToUser = false
  private val aligning get() = null != pendingLayout
  private val autoFrame = Runnable { advanceAuto() }
  private val minute = object : Runnable {
    override fun run() {
      if (visibleToUser && null != source) {
        decoration.updateTime()
        preview.updateTime()
        invalidate()
        postDelayed(this, 60000L - System.currentTimeMillis() % 60000L)
      }
    }
  }

  var readingPercent = 0f
    set(value) {
      val percent = if (value.isFinite()) { value.coerceIn(0f, 100f) } else { 0f }
      if (field != percent) {
        field = percent
        decoration.updateProgress(percent)
        invalidate()
      }
    }
  var batteryPercent = -1
    set(value) {
      val charge = value.coerceIn(-1, 100)
      if (field != charge) {
        field = charge
        invalidate()
      }
    }

  // During a width change the current frame still represents the active anchor and can be captured for closing.
  val pageReady get() = null != window && !(pendingLayout?.jump ?: false)

  val atEnd: Boolean
    get() {
      val data = window ?: return false
      if (scrolling) {
        return endsBook(data.after.lastOrNull() ?: data.page) && scroll >= scrollLimit(data.contentHeight, pageHeight)
      }
      val last = if (2 == columns) { data.after.firstOrNull() ?: data.page } else { data.page }
      return endsBook(last)
    }
  var location = Position()
    private set
  var percentAt: ((Position) -> Float)? = null
  var onLocation: ((Position) -> Unit)? = null
  var onBookmarkChanged: ((Boolean) -> Unit)? = null
  var onPaperChanged: (() -> Unit)? = null
  var onTextSelectionChanged: ((Selection?, RectF?, RectF?) -> Unit)? = null
  var onError: ((String) -> Unit)? = null
  var onInteraction: (() -> Unit)? = null
  var onAutoEnd: (() -> Unit)? = null

  private fun endsBook(sheet: Sheet) = source?.chapters?.lastIndex == sheet.start.chapter && sheet.lastLine

  fun bind(owner: CoroutineScope, novel: Novel, position: Position, options: ReadingStyle) {
    if (source !== novel || location != position) {
      pageClock.reset()
    }
    scope = owner
    source = novel
    if (settings.texture != options.texture) {
      paper = null
    }
    settings = options
    location = position
    removeCallbacks(minute)
    minute.run()
    reset()
  }

  fun close() {
    percentAt = null
    onLocation = null
    onBookmarkChanged = null
    onPaperChanged = null
    onTextSelectionChanged = null
    onError = null
    onInteraction = null
    onAutoEnd = null
    removeCallbacks(minute)
    removeCallbacks(autoFrame)
    autoMode = null
    pageClock.reset()
    load?.cancel()
    load = null
    pendingLayout = null
    stopMotion()
    window = null
    bookmarks = BookmarkIndex(emptyList())
    bookmarked = null
    visibleBookmark = null
    engine = null
    source = null
    scope = null
    paper = null
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (null != source && null == load) {
      reset()
    }
  }

  override fun onVisibilityAggregated(isVisible: Boolean) {
    super.onVisibilityAggregated(isVisible)
    visibleToUser = isVisible
    if (!isVisible && (tracking || null != cornerFold || null != animation || null != selection || null != arcRenderer)) {
      stopMotion()
    }
    removeCallbacks(minute)
    minute.run()
    scheduleAuto()
  }

  override fun onDetachedFromWindow() {
    visibleToUser = false
    removeCallbacks(minute)
    scheduleAuto()
    load?.cancel()
    load = null
    pendingLayout = null
    stopMotion()
    super.onDetachedFromWindow()
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    // Insets may change without resizing the window. Keep page geometry independent of the safe text area.
    val end = (width - paddingRight).coerceAtLeast(paddingLeft)
    val lower = (height - paddingBottom).coerceAtLeast(paddingTop)
    if (changed || viewport.left != paddingLeft || viewport.top != paddingTop || viewport.right != end || viewport.bottom != lower) {
      viewport.set(paddingLeft, paddingTop, end, lower)
      reset()
    }
  }

  private fun pageArea(): PageArea {
    val safeWidth = viewport.width()
    val left = viewport.left + min(safeWidth * .22f, settings.left.dpf)
    val right = viewport.right - min(safeWidth * .22f, settings.right.dpf)
    // Asymmetric cutouts and side navigation must not move the gutter away from the spine.
    val outside = max(left, width - right)
    val layout = settings.pageLayout(safeWidth > viewport.height() && width * .5f > outside + decoration.halfGutter, autoMode)
    if (2 == layout.columns) {
      val column = (width * .5f - outside - decoration.halfGutter).toInt()
      return PageArea(layout, outside, width - outside, max(1, column))
    }
    return PageArea(layout, left, right, max(1, (right - left).toInt()))
  }

  private fun reset() {
    if (null == source || viewport.isEmpty) {
      return
    }
    previewPosition = null
    area = pageArea()
    val safeHeight = viewport.height()
    val top = min(safeHeight * .25f, max(decoration.margin, settings.top.dpf))
    val bottom = min(safeHeight * .25f, max(decoration.margin, settings.bottom.dpf))
    y0 = viewport.top + top
    pageHeight = max(1, (safeHeight - top - bottom).toInt())
    engine = null
    window = null
    // Imports can replace the same file. Bundled textures can survive pagination changes.
    if (settings.texture is PaperTexture.Imported) {
      paper = null
    }
    paper?.let { positionPaper(it) }
    jump(location)
  }

  private fun stopMotion() {
    scroller.forceFinished(true)
    animation?.cancel()
    animation = null
    previousMode = null
    tracking = false
    dragDirection = 0
    pendingCorner = null
    cornerFold = null
    arcRenderer = null
    drag = 0f
    clearTextSelection()
  }

  fun jump(position: Position) {
    stopMotion()
    if (location != position) {
      pageClock.reset()
    }
    scroll = 0f
    location = position
    request(position, LayoutRequest(pageArea(), jump = true))
  }

  private fun request(position: Position, layout: LayoutRequest? = null) {
    val book = source ?: return
    val config = settings
    val target = layout?.area ?: area
    val oldEngine = engine.takeIf { columnWidth == target.columnWidth }
    val cachedPaper = paper
    val app = context.applicationContext
    val w = target.columnWidth
    val h = pageHeight
    val continuous = target.layout.scrolling
    if (0 >= width || 0 >= height) {
      return
    }
    load?.cancel()
    pendingLayout = layout
    if (null != layout) {
      scheduleAuto()
    }
    load = scope?.launch {
      try {
        val result = withContext(Dispatchers.Default) {
          layoutLock.withLock {
            val typesetter = oldEngine ?: Typesetting(app, book, config, w, h)
            val background = if (null == oldEngine && null == cachedPaper) {
              when (val texture = config.texture) {
                is PaperTexture.Imported -> sampled(texture.file, w, h)
                is PaperTexture.Bundled  -> BitmapFactory.decodeResource(app.resources, texture.resource)
                null                     -> null
              }
            } else {
              cachedPaper
            }
            Triple(typesetter, typesetter.window(position, continuous), background)
          }
        }
        val previous = if (null != layout && layout.animate) {
          window?.let { ModeFrame(area, it, scroll, engine) }
        } else {
          null
        }
        engine = result.first
        window = result.second
        if (paper !== result.third) {
          paper = result.third
          paper?.let { positionPaper(it) }
        }
        if (null != layout) {
          pendingLayout = null
          area = target
          scroll = alignedScroll(result.second, position)
          showLayout(previous)
        } else {
          updateBookmark()
        }
        scheduleAuto()
        invalidate()
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        // A failed layout from an earlier mode must not stop its replacement.
        currentCoroutineContext().ensureActive()
        pendingLayout = null
        if (null != autoMode) {
          finishAuto()
        }
        onError?.invoke(context.getString(R.string.reader_layout_failed))
      }
    }
  }

  private fun publish(position: Position) {
    if (location.chapter != position.chapter) {
      updateHeading(position)
    }
    location = position
    onLocation?.invoke(position)
  }

  private fun updateHeading(position: Position) {
    val chapter = source?.chapters?.getOrNull(position.chapter) ?: return
    decoration.updateHeading(chapter.title, columnWidth.toFloat(), settings.ink, settings.eink)
  }

  fun updateTurnMode(mode: Mode) {
    if (settings.mode == mode) {
      return
    }
    settings = settings.copy(mode = mode)
    if (null != source && null == autoMode && !viewport.isEmpty) {
      if (null == previousMode && (tracking || null != animation)) {
        stopMotion()
      }
      switchLayout(animate = true)
      invalidate()
    }
  }

  fun setAutoReading(mode: AutoMode?, secondsPerPage: Int, paused: Boolean) {
    val changed = autoMode != mode
    if (!changed && autoSeconds == secondsPerPage && autoPaused == paused) {
      return
    }
    autoMode = mode
    autoSeconds = secondsPerPage.coerceAtLeast(1)
    autoPaused = paused
    if (changed || (paused && (tracking || null != cornerFold || null != animation))) {
      stopMotion()
    }
    if (changed) {
      pageClock.reset()
      switchLayout(animate = false)
    }
    scheduleAuto()
    invalidate()
  }

  private fun alignedScroll(data: Window, position: Position): Float {
    if (!scrolling) {
      return 0f
    }
    val bottom = scrollLimit(data.contentHeight, pageHeight)
    return data.page.y(position.offset).coerceIn(0, bottom).toFloat()
  }

  private fun showLayout(previous: ModeFrame?, start: Float = 0f) {
    previewPosition = null
    updateHeading(location)
    if (null != previous) {
      animateMode(previous, start)
    }
    publish(location)
    updateBookmark()
  }

  private fun switchLayout(animate: Boolean) {
    val next = pageArea()
    val pending = pendingLayout
    if (next == (pending?.area ?: area)) {
      return
    }
    if (null != pending) {
      if (pending.jump) {
        jump(location)
        return
      }
      // The user can return to the still-visible layout before the other width finishes.
      load?.cancel()
      pendingLayout = null
      if (area == next) {
        return
      }
    }
    val data = window
    if (null == data) {
      reset()
      return
    }
    val reversing = previousMode?.takeIf { animate && it.area == next }
    val previous = if (animate) { ModeFrame(area, data, scroll, engine) } else { null }
    stopMotion()
    if (null != reversing) {
      // Both endpoints are still available during the blend. Swap them without reflowing again.
      area = reversing.area
      engine = reversing.engine
      window = reversing.data
      scroll = reversing.scroll
      showLayout(previous, 1f - modeFraction)
      return
    }
    val needsMore = next.layout.scrolling && data.contentHeight - data.page.height < pageHeight && !endsBook(data.after.lastOrNull() ?: data.page)
    if (columnWidth != next.columnWidth || needsMore) {
      // Keep the visible sheets, paper and spine together until their replacement is ready.
      request(location, LayoutRequest(next, jump = false, animate = animate))
      return
    }
    area = next
    scroll = alignedScroll(data, location)
    showLayout(previous)
  }

  private fun scheduleAuto() {
    removeCallbacks(autoFrame)
    val now = SystemClock.uptimeMillis()
    val data = window
    // A fast reader may exhaust prefetched sheets before the worker refills the window.
    val ready = null != autoMode && !autoPaused && visibleToUser && !aligning && null != data &&
      (atEnd || if (scrolling) {
        scroll < scrollLimit(data.contentHeight, pageHeight)
      } else {
        data.after.size >= columns
      })
    pageClock.setRunning(now, ready, autoSeconds)
    if (ready) {
      if (settings.eink && !atEnd) {
        postDelayed(autoFrame, pageClock.remainingMillis(now))
      } else {
        postOnAnimation(autoFrame)
      }
    }
  }

  private fun advanceAuto() {
    val data = window ?: return
    val mode = autoMode ?: return
    if (autoPaused || !visibleToUser || aligning) {
      return
    }
    if (atEnd) {
      finishAuto()
      return
    }
    val now = SystemClock.uptimeMillis()
    val fraction = pageClock.fraction(now)
    if (scrolling) {
      pageClock.consume(now)
      moveScroll((pageHeight * fraction).toFloat())
    } else if (1.0 <= fraction) {
      val target = data.after.getOrNull(columns - 1)
      if (null != target) {
        pageClock.consume(now)
        promote(data, target)
      }
    } else if (!settings.eink) {
      invalidate()
    }
    if (mode != autoMode || aligning || autoPaused) {
      return
    }
    if (atEnd) {
      finishAuto()
    } else {
      scheduleAuto()
    }
  }

  private fun finishAuto() {
    // The last lines may be in a second, short sheet when returning to paged reading.
    val data = window
    if (scrolling && Mode.SCROLL != settings.mode && atEnd && null != data && data.after.isNotEmpty()) {
      scroll = 0f
      promote(data, data.after.last())
    }
    setAutoReading(null, autoSeconds, false)
    onAutoEnd?.invoke()
  }

  private fun panes(data: Window, direction: Int): List<Sheet> = when {
    // A jump can put the second sheet on the left. Preview the same pair promote() will publish.
    0 > direction && 2 == columns && 1 == data.before.size -> listOf(data.before.first(), data.page)
    0 > direction                                          -> data.before.takeLast(columns)
    0 < direction                                          -> data.after.drop(columns - 1).take(columns)
    else                                                   -> listOf(data.page) + data.after.take(columns - 1)
  }

  fun turn(next: Boolean, animate: Boolean = true) = turnAt(next, animate, height * .5f)

  private fun turnAt(next: Boolean, animate: Boolean, y: Float): Boolean {
    val data = window ?: return false
    if (null != animation || null != autoMode || null != cornerFold || 0 != dragDirection || aligning) {
      return false
    }
    clearTextSelection()
    if (scrolling) {
      val distance = (pageHeight * .85f).toInt() * if (next) { 1 } else { -1 }
      if (next && atEnd || !next && data.before.isEmpty() && 0f >= scroll) {
        return false
      }
      if (animate && 0 < settings.duration) {
        scroller.startScroll(0, 0, 0, distance, settings.duration)
        lastScroll = 0
        postInvalidateOnAnimation()
      } else {
        moveScroll(distance.toFloat())
      }
      return true
    }
    val target = panes(data, if (next) { 1 } else { -1 }).firstOrNull() ?: return false
    if (!animate || Mode.INSTANT == settings.mode || 0 == settings.duration) {
      promote(data, target)
    } else if (Mode.CURL == settings.mode) {
      val corner = PageCorner.forTurn(next, y, height.toFloat())
      val fold = createFold(corner, y)
      cornerFold = fold
      val lift = min(fold.width * .4f, height * .18f)
      animateTurn(1f, { fraction ->
        fold.pull(2f * fold.width * fraction, 4f * lift * fraction * (1f - fraction))
      }) {
        cornerFold = null
        promote(data, target)
      }
    } else {
      slide(if (next) { -1f } else { 1f }) { promote(data, target) }
    }
    return true
  }

  private fun promote(data: Window, target: Sheet) {
    drag = 0f
    arcRenderer?.finish()
    // Display the cached destination on the final frame, without flashing the old page.
    val cached = data.before + data.page + data.after
    val index = cached.indexOf(target)
    window = Window(cached.take(index).takeLast(2), target, cached.drop(index + 1).take(4))
    request(target.start)
    publish(target.start)
    updateBookmark()
    invalidate()
  }

  private fun createFold(corner: PageCorner, y: Float): CornerFold {
    val straight = PageCorner.straight(y, height.toFloat())
    return CornerFold(corner, width.toFloat() / columns, height.toFloat(), straight, spread = 2 == columns)
  }

  private fun moveCorner(fold: CornerFold, x: Float, y: Float) {
    fold.follow(gripX, x, y, minimumGrip)
    invalidate()
  }

  private fun releaseCorner(fold: CornerFold, event: MotionEvent) {
    val data = window
    val released = MotionEvent.ACTION_UP == event.actionMasked
    if (released) {
      moveCorner(fold, event.x, event.y)
    }
    val travel = fold.corner.inward(event.x - gripX)
    val commit = released && fold.corner.commits(travel, fold.width, velocityX, flingThreshold)
    val target = if (commit && null != data) { panes(data, fold.corner.direction).firstOrNull() } else { null }
    val startX = fold.reach
    val startY = fold.lift
    // A turned leaf travels two leaf widths, landing on the opposite side in a spread.
    val end = if (null == target) { 0f } else { 2f * fold.width }
    val remaining = abs(end - startX) / (2f * fold.width)
    animateTurn(remaining, { fraction ->
      fold.pull(startX + (end - startX) * fraction, startY * (1f - fraction))
    }) {
      cornerFold = null
      if (null != target && null != data) {
        promote(data, target)
      }
      invalidate()
    }
  }

  private fun slide(end: Float, done: () -> Unit = {}) {
    val start = drag
    animateTurn(abs(end - start), { fraction -> drag = start + (end - start) * fraction }) {
      drag = end
      arcRenderer?.finish()
      done()
    }
  }

  private fun animateTurn(remaining: Float, update: (Float) -> Unit, done: () -> Unit) {
    if (0f == remaining || 0 == settings.duration) {
      update(1f)
      done()
      invalidate()
      return
    }
    animatePage(max(60L, (settings.duration * remaining).toLong()), PathInterpolator(.2f, 0f, .1f, 1f), update, done)
  }

  private fun animateMode(previous: ModeFrame, start: Float) {
    if (1f <= start || !visibleToUser || !isAttachedToWindow || null != autoMode ||
      settings.eink || 0 == settings.duration || !ReaderMotion.enabled(context)) {
      return
    }
    if (previous.area.layout.columns != columns) {
      val chapter = source?.chapters?.getOrNull(location.chapter) ?: return
      preview.let {
        it.updateHeading(chapter.title, previous.area.columnWidth.toFloat(), settings.ink, settings.eink)
        it.updateProgress(readingPercent)
        it.updateTime()
      }
    }
    previousMode = previous
    modeFraction = start
    val duration = (ReaderMotion.MODE_DURATION * (1f - start)).toLong()
    animatePage(duration, PathInterpolator(.4f, 0f, .2f, 1f), { modeFraction = start + (1f - start) * it }) {
      previousMode = null
    }
  }

  private fun animatePage(duration: Long, curve: PathInterpolator, update: (Float) -> Unit, done: () -> Unit) {
    val animator = ValueAnimator.ofFloat(0f, 1f)
    animation = animator
    animator.let {
      it.duration = duration
      it.interpolator = curve
      it.addUpdateListener { value ->
        update(value.animatedFraction)
        invalidate()
      }
      it.addListener(object : android.animation.AnimatorListenerAdapter() {
        override fun onAnimationCancel(animation: android.animation.Animator) {
          this@ReaderView.animation = null
        }

        override fun onAnimationEnd(animation: android.animation.Animator) {
          if (this@ReaderView.animation === animation) {
            this@ReaderView.animation = null
            done()
          }
        }
      })
      it.start()
    }
  }

  private var lastScroll = 0

  override fun computeScroll() {
    if (scroller.computeScrollOffset()) {
      val y = scroller.currY
      moveScroll((y - lastScroll).toFloat())
      lastScroll = y
      postInvalidateOnAnimation()
    }
  }

  private fun moveScroll(delta: Float) {
    val old = window ?: return
    val wasAtEnd = atEnd
    var data = old
    val bottom = scrollLimit(old.contentHeight, pageHeight).toFloat()
    scroll = (scroll + delta).coerceAtMost(bottom)
    while (0f > scroll && data.before.isNotEmpty()) {
      val page = data.before.last()
      data = Window(data.before.dropLast(1), page, listOf(data.page) + data.after)
      scroll += page.height
    }
    while (scroll >= data.page.height && data.after.isNotEmpty()) {
      scroll -= data.page.height
      data = Window((data.before + data.page).takeLast(2), data.after.first(), data.after.drop(1))
    }
    scroll = scroll.coerceAtLeast(0f)
    if (old !== data) {
      window = data
      request(data.page.start)
    }
    val first = scrollAnchor(location, data.page.start.chapter, data.page.lineStart(scroll), 0f <= delta)
    if (location != first || wasAtEnd != atEnd) {
      publish(first)
    }
    // A new line can enter at the bottom before the top line changes.
    updateBookmark()
    invalidate()
  }

  private fun positionPaper(bitmap: Bitmap) {
    if (settings.texture !is PaperTexture.Bundled) {
      paperMatrix.setScale(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
      return
    }
    // Rotate the sheet with the screen, then crop evenly to avoid stretching the grain on tablets.
    val rotate = (width > height) != (bitmap.width > bitmap.height)
    val w = if (rotate) { bitmap.height } else { bitmap.width }
    val h = if (rotate) { bitmap.width } else { bitmap.height }
    val scale = max(width.toFloat() / w, height.toFloat() / h)
    paperMatrix.run {
      setTranslate(-bitmap.width * .5f, -bitmap.height * .5f)
      if (rotate) {
        postRotate(90f)
      }
      postScale(scale, scale)
      postTranslate(width * .5f, height * .5f)
    }
    onPaperChanged?.invoke()
  }

  /** The canvas origin must match the page origin so an overlay samples the same grain. */
  fun drawPaperTexture(canvas: Canvas) {
    paper?.let { canvas.drawBitmap(it, paperMatrix, paperPaint) }
  }

  private fun background(canvas: Canvas) {
    canvas.drawColor(settings.paper)
    drawPaperTexture(canvas)
  }

  override fun onDraw(canvas: Canvas) {
    // Until bind supplies the book's paper color, keep the activity's matching background.
    if (null == source) {
      return
    }
    val data = window
    if (null == data) {
      background(canvas)
      drawSpine(canvas)
      return
    }
    previousMode?.let {
      drawModeChange(canvas, data, it)
      return
    }
    drawPages(canvas, data)
    selection?.draw(canvas, viewport) { lens ->
      background(lens)
      clipText(lens)
      if (scrolling) {
        drawScroll(lens, data)
      } else {
        drawSheets(lens, panes(data, 0))
      }
    }
  }

  private fun drawModeChange(canvas: Canvas, data: Window, previous: ModeFrame) {
    val old = previous.area
    if (old.layout.columns == columns) {
      // Move the existing lines without publishing intermediate scroll positions.
      val offset = previous.scroll + (scroll - previous.scroll) * modeFraction
      val continuous = if (scrolling) { modeFraction } else { 1f - modeFraction }
      val first = min(pageHeight, data.page.height)
      val bottom = y0 + first + (pageHeight - first) * continuous
      background(canvas)
      canvas.let {
        it.save()
        it.clipRect(viewport.left.toFloat(), y0, viewport.right.toFloat(), bottom)
        drawScroll(it, data, x0, offset)
        it.restore()
      }
      decoration.draw(canvas, x0, x1, y0, y0 + pageHeight, viewport, batteryPercent)
      return
    }

    // Different line breaks cannot slide together. Blend the complete layouts, including the spine.
    drawPages(canvas, data)
    val alpha = (255f * (1f - modeFraction)).toInt()
    canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), alpha)
    background(canvas)
    canvas.save()
    clipText(canvas)
    if (old.layout.scrolling) {
      drawScroll(canvas, previous.data, old.left, previous.scroll)
    } else {
      previous.data.let {
        it.page.draw(canvas, old.left, y0, null)
        it.after.firstOrNull()?.draw(canvas, old.right - old.columnWidth, y0, null)
      }
    }
    canvas.restore()
    preview.draw(canvas, old.left, old.right, y0, y0 + pageHeight, viewport, batteryPercent)
    if (2 == old.layout.columns) {
      decoration.drawSpine(canvas, width * .5f, height.toFloat())
    }
    canvas.restore()
  }

  private fun drawSpine(canvas: Canvas) {
    if (2 == columns) {
      decoration.drawSpine(canvas, width * .5f, height.toFloat())
    }
  }

  private fun drawPages(canvas: Canvas, data: Window) {
    val fold = cornerFold
    val sweeping = AutoMode.COVER == autoMode && !settings.eink && data.after.isNotEmpty()
    when {
      scrolling                                   -> {
        background(canvas)
        canvas.save()
        clipText(canvas)
        drawScroll(canvas, data)
        canvas.restore()
        decoration.draw(canvas, x0, x1, y0, y0 + pageHeight, viewport, batteryPercent)
      }
      sweeping                                    -> drawSweep(canvas, data)
      null != fold                                -> {
        drawPage(canvas, data, 0)
        drawSpine(canvas)
        cornerRenderer.draw(canvas, fold, settings.paper, { background(canvas) }, { drawSpine(canvas) }) {
          drawContent(canvas, data, it)
        }
        return
      }
      0f == drag || Mode.INSTANT == settings.mode -> drawPage(canvas, data, 0)
      2 == columns && Mode.ARC == settings.mode   -> {
        drawSpreadArc(canvas, data)
        return
      }
      2 == columns                                -> drawSpreadTurn(canvas, data)
      else                                        -> drawMovingPage(canvas, data)
    }
    drawSpine(canvas)
  }

  private fun clipText(canvas: Canvas) {
    canvas.clipRect(viewport.left.toFloat(), y0, viewport.right.toFloat(), y0 + pageHeight)
  }

  private fun drawScroll(canvas: Canvas, data: Window, left: Float = x0, offset: Float = scroll) {
    var y = y0 - offset
    for (index in 0..data.after.size) {
      val sheet = if (0 == index) { data.page } else { data.after[index - 1] }
      sheet.draw(canvas, left, y, textSelection, selection?.tint ?: 0)
      y += sheet.height
      if (y >= y0 + pageHeight) {
        break
      }
    }
  }

  private fun drawSpreadTurn(canvas: Canvas, data: Window) {
    val spine = width * .5f
    val forward = 0f > drag
    val destination = if (forward) { 1 } else { -1 }
    val verso = .5f < abs(drag)
    val right = forward != verso
    val side = if (right) { 1f } else { -1f }
    val face = if (verso) { destination } else { 0 }
    val underneath = if (verso) { 0 } else { destination }
    val visible = spine * abs(1f - 2f * abs(drag))
    val edge = spine + side * visible
    val h = height.toFloat()

    // Before the midpoint the outgoing leaf closes against the spine. Beyond it,
    // the reverse side opens onto the other half. The opposite half never slides.
    canvas.let {
      it.save()
      it.clipRect(if (right) { 0f } else { spine }, 0f, if (right) { spine } else { width.toFloat() }, h)
      drawPage(it, data, face)
      it.restore()
    }

    val slide = Mode.SLIDE == settings.mode
    canvas.let {
      it.save()
      it.clipRect(if (right) { edge } else { 0f }, 0f, if (right) { width.toFloat() } else { edge }, h)
      drawPage(it, data, underneath, if (slide) { side * visible } else { 0f })
      it.restore()
    }
    if (0f >= visible) {
      return
    }
    canvas.let {
      it.save()
      it.clipRect(min(spine, edge), 0f, max(spine, edge), h)
      drawPage(it, data, face, side * (visible - spine))
      it.restore()
    }
    if (!slide) {
      canvas.let {
        it.save()
        it.translate(spine, 0f)
        it.scale(side, 1f)
        cornerRenderer.cover(it, visible, spine, h)
        it.restore()
      }
    }
  }

  private fun drawSpreadArc(canvas: Canvas, data: Window) {
    val spine = width * .5f
    val h = height.toFloat()
    val forward = 0f > drag
    val side = if (forward) { 1f } else { -1f }
    val arc = SpreadArc(spine, abs(drag))

    // The reverse of the turning sheet settles onto the other page behind its
    // free edge. The crease belongs to this backing spread, never to the roll.
    val split = spine + side * min(0f, arc.edge)
    canvas.let {
      it.save()
      it.clipRect(if (forward) { 0f } else { split }, 0f, if (forward) { split } else { width.toFloat() }, h)
      drawPage(it, data, 0)
      it.restore()
    }
    canvas.let {
      it.save()
      it.clipRect(if (forward) { split } else { 0f }, 0f, if (forward) { width.toFloat() } else { split }, h)
      drawPage(it, data, if (forward) { 1 } else { -1 })
      it.restore()
    }
    drawSpine(canvas)
    if (arc.tangent >= arc.edge) {
      return
    }

    // Mirror both the capture and the projection so the letters stay upright.
    val renderer = arcRenderer ?: ArcRenderer(spine, height).also { arcRenderer = it }
    canvas.let { target ->
      target.save()
      target.translate(spine, 0f)
      target.scale(side, 1f)
      val drawn = renderer.drawSpread(target, arc) {
        it.scale(side, 1f)
        it.translate(-spine, 0f)
        drawPage(it, data, 0)
      }
      if (!drawn) {
        target.save()
        target.clipRect(arc.tangent, 0f, arc.edge, h)
        target.scale(side, 1f)
        drawPage(target, data, 0, -spine - side * 2f * arc.travel)
        target.restore()
      }
      cornerRenderer.shadeSpread(target, arc, h)
      target.restore()
    }
  }

  private fun drawMovingPage(canvas: Canvas, data: Window) {
    val forward = 0f > drag
    val dx = drag * width
    if (Mode.SLIDE == settings.mode) {
      val direction = if (forward) { 1 } else { -1 }
      drawPage(canvas, data, direction, dx + direction * width)
      drawPage(canvas, data, 0, dx)
      return
    }
    // A reverse drag brings the previous sheet back over the stationary current page.
    val edge = if (forward) { width + dx } else { dx }
    val upper = if (forward) { 0 } else { -1 }
    drawPage(canvas, data, if (forward) { 1 } else { 0 })
    if (0f >= edge) {
      return
    }
    if (Mode.ARC == settings.mode && edge < width) {
      val renderer = arcRenderer ?: ArcRenderer(width.toFloat(), height).also { arcRenderer = it }
      if (renderer.draw(canvas, edge) { drawPage(it, data, upper) }) {
        cornerRenderer.cover(canvas, edge, width.toFloat(), height.toFloat(), arc = true)
        return
      }
    }
    drawPage(canvas, data, upper, edge - width)
    cornerRenderer.cover(canvas, edge, width.toFloat(), height.toFloat())
  }

  private fun drawPage(canvas: Canvas, data: Window, direction: Int, shift: Float = 0f) {
    canvas.let {
      it.save()
      it.translate(shift, 0f)
      it.clipRect(0f, 0f, width.toFloat(), height.toFloat())
      background(it)
      drawContent(it, data, direction)
      it.restore()
    }
  }

  private fun drawContent(canvas: Canvas, data: Window, direction: Int) {
    canvas.save()
    clipText(canvas)
    val pages = panes(data, direction)
    drawSheets(canvas, pages)
    canvas.restore()
    val labels = if (0 == direction || pages.isEmpty()) { decoration } else { previewFor(pages) }
    labels.draw(canvas, x0, x1, y0, y0 + pageHeight, viewport, batteryPercent)
  }

  private fun previewFor(pages: List<Sheet>): PageDecoration {
    val start = pages.first().start
    if (previewPosition != start) {
      val chapter = source?.chapters?.getOrNull(start.chapter) ?: return decoration
      preview.let {
        it.updateHeading(chapter.title, columnWidth.toFloat(), settings.ink, settings.eink)
        it.updateProgress(if (endsBook(pages.last())) { 100f } else { percentAt?.invoke(start) ?: readingPercent })
        it.updateTime()
      }
      previewPosition = start
    }
    return preview
  }

  private fun drawSweep(canvas: Canvas, data: Window) {
    val split = (height * pageClock.fraction(SystemClock.uptimeMillis())).toFloat()
    // Both sheets stay at their own page origin. Only their clipping boundaries move.
    canvas.let {
      it.save()
      it.clipRect(0f, 0f, width.toFloat(), split)
      drawPage(it, data, 1)
      it.restore()
    }
    canvas.let {
      it.save()
      it.clipRect(0f, split, width.toFloat(), height.toFloat())
      drawPage(it, data, 0)
      it.restore()
    }
    // A softer edge leaves the text legible as the slow automatic sweep passes over it.
    canvas.let {
      it.save()
      it.translate(width.toFloat(), 0f)
      it.rotate(90f)
      cornerRenderer.cover(it, split, height.toFloat(), width.toFloat(), strength = .5f)
      it.restore()
    }
  }

  private fun columnLeft(index: Int) = if (0 == index || scrolling) { x0 } else { x1 - columnWidth }

  private fun drawSheets(canvas: Canvas, pages: List<Sheet>) {
    pages.forEachIndexed { index, sheet ->
      sheet.draw(canvas, columnLeft(index), y0, textSelection, selection?.tint ?: 0)
    }
  }

  private fun hit(x: Float, y: Float): Pair<Sheet, Int>? {
    val data = window ?: return null
    if (y !in y0..(y0 + pageHeight)) {
      return null
    }
    var top = y0 - scroll
    val sheets = if (scrolling) { listOf(data.page) + data.after } else { panes(data, 0) }
    for ((index, sheet) in sheets.withIndex()) {
      val left = columnLeft(index)
      if (x in left..left + columnWidth && y in top..top + sheet.height) {
        return sheet to sheet.at(x - left, y - top)
      }
      if (scrolling) {
        top += sheet.height
      }
    }
    return null
  }

  private fun beginSelection(x: Float, y: Float) {
    val data = window ?: return
    val pages = ArrayList<SelectionPage>()
    var top = if (scrolling) { y0 - scroll } else { y0 }
    for (index in 0..data.after.size) {
      if (top >= y0 + pageHeight || (!scrolling && index >= columns)) {
        break
      }
      val sheet = if (0 == index) { data.page } else { data.after[index - 1] }
      val left = columnLeft(index)
      val visible = RectF(left, max(top, y0), left + columnWidth, min(top + sheet.height, y0 + pageHeight))
      if (!visible.isEmpty) {
        pages.add(SelectionPage(sheet, left, top, visible))
      }
      if (scrolling) {
        top += sheet.height
      }
    }
    selection = TextSelection.begin(pages, x, y, settings) ?: return
    parent?.requestDisallowInterceptTouchEvent(true)
    pendingCorner = null
    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    onTextSelectionChanged?.invoke(textSelection, null, null)
    invalidate()
  }

  fun clearTextSelection() {
    if (null == selection) {
      return
    }
    selection = null
    tracking = false
    parent?.requestDisallowInterceptTouchEvent(false)
    onTextSelectionChanged?.invoke(null, null, null)
    invalidate()
  }

  private fun adjustSelection(state: TextSelection, event: MotionEvent) {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        // A dismissal consumes the entire gesture, including taps in the page-turn zones.
        if (!state.grab(event.x, event.y)) {
          clearTextSelection()
          return
        }
        parent?.requestDisallowInterceptTouchEvent(true)
        onTextSelectionChanged?.invoke(state.value, null, null)
      }
      MotionEvent.ACTION_MOVE -> state.move(event.x, event.y)
      MotionEvent.ACTION_UP   -> {
        state.release()
        parent?.requestDisallowInterceptTouchEvent(false)
        onTextSelectionChanged?.invoke(state.value, state.first, state.last)
      }
      else                    -> clearTextSelection()
    }
    invalidate()
  }

  fun setBookmarks(positions: List<Position>) {
    bookmarks = BookmarkIndex(positions)
    updateBookmark()
  }

  private fun updateBookmark() {
    val data = window ?: return
    visibleBookmark = if (bookmarks.isEmpty) { null } else { firstVisibleBookmark(data) }
    val present = null != visibleBookmark
    if (bookmarked != present) {
      bookmarked = present
      onBookmarkChanged?.invoke(present)
    }
  }

  private fun firstVisibleBookmark(data: Window): Position? {
    var top = if (scrolling) { -scroll } else { 0f }
    for (index in 0..data.after.size) {
      if (pageHeight <= top || (!scrolling && columns <= index)) {
        break
      }
      val sheet = if (0 == index) { data.page } else { data.after[index - 1] }
      val start = if (0f > top) { sheet.lineStart(-top) } else { sheet.start.offset }
      val end = sheet.lineEnd(min(sheet.height.toFloat(), pageHeight - top))
      bookmarks.first(sheet.start.chapter, start, end)?.let {
        return Position(sheet.start.chapter, it)
      }
      if (scrolling) {
        top += sheet.height
      }
    }
    return null
  }

  fun excerpt(): Selection? {
    val sheet = window?.page ?: return null
    val text = sheet.source.text
    val start = location.offset.coerceIn(0, text.length)
    val end = min(start + 40, text.length)
    return Selection(sheet.start.copy(offset = start), end, text.substring(start, end))
  }

  private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
    override fun onDown(e: MotionEvent): Boolean {
      vertical = false
      dragDirection = 0
      scroller.forceFinished(true)
      return true
    }

    override fun onSingleTapUp(e: MotionEvent): Boolean {
      val pair = hit(e.x, e.y)
      if (null != pair) {
        val link = pair.first.source.styles.firstOrNull { Style.LINK == it.type && pair.second in it.start until it.end }
        if (null != link) {
          source?.link(link.value)?.let { jump(it) }
          return true
        }
      }
      val center = if (2 == columns) { width * .5f } else { viewport.exactCenterX() }
      val menu = if (2 == columns) { max(24.dpf, width * .05f) } else { viewport.width() * .2f }
      when {
        e.x < center - menu -> turnAt(false, true, e.y)
        e.x > center + menu -> turnAt(true, true, e.y)
        else                -> performClick()
      }
      return true
    }

    override fun onLongPress(e: MotionEvent) {
      if (!tracking || !isAttachedToWindow || aligning || null != autoMode) {
        return
      }
      beginSelection(e.x, e.y)
    }

    override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
      if (null == e1) {
        return false
      }
      val dx = e2.x - e1.x
      val dy = e2.y - e1.y
      val corner = pendingCorner
      pendingCorner = null
      if (0 == dragDirection && !vertical && null == cornerFold) {
        val side = PageCorner.forTurn(0f > dx, e1.y, height.toFloat())
        val fromCorner = null != corner && corner.startsFold(dx, dy)
        val curl = Mode.CURL == settings.mode && side.startsFold(dx, dy)
        vertical = !fromCorner && !curl && abs(dy) > abs(dx)
        if (!vertical && !scrolling && !aligning) {
          val data = window
          if (null == data || panes(data, side.direction).isEmpty()) {
            // A reversal at the first or last page must not start a second turn.
            vertical = true
            return true
          }
          if (fromCorner || Mode.CURL == settings.mode) {
            cornerFold = createFold(side, e1.y)
          } else {
            dragDirection = side.direction
          }
        }
      }
      val fold = cornerFold
      when {
        scrolling          -> moveScroll(distanceY)
        null != fold       -> moveCorner(fold, e2.x, e2.y)
        0 != dragDirection -> {
          val progress = (-dragDirection * dx / width).coerceIn(0f, 1f)
          drag = -dragDirection * progress
          invalidate()
        }
      }
      return true
    }

    override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
      if (null != cornerFold || 0 != dragDirection) {
        this@ReaderView.velocityX = velocityX
      } else if (scrolling) {
        lastScroll = 0
        scroller.fling(0, 0, 0, -velocityY.toInt(), 0, 0, -pageHeight * 4, pageHeight * 4)
        postInvalidateOnAnimation()
      }
      return true
    }
  })

  override fun performClick(): Boolean = super.performClick()

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (null != animation || aligning) {
      return true
    }
    if (MotionEvent.ACTION_DOWN == event.actionMasked) {
      onInteraction?.invoke()
    }
    if (null != autoMode) {
      return super.onTouchEvent(event)
    }
    selection?.let { state ->
      // Finish the detector's long press before a handle can take ownership of the next gesture.
      if (tracking) {
        cancelDetector(event)
        tracking = false
      }
      adjustSelection(state, event)
      return true
    }
    if (MotionEvent.ACTION_DOWN == event.actionMasked) {
      tracking = true
      gripX = event.x
      velocityX = 0f
      // The corner stays reachable below a cutout, but the fold still pivots on the physical screen edge.
      val safeWidth = viewport.width().toFloat()
      val safeHeight = viewport.height().toFloat()
      val x = (gripX - viewport.left).coerceIn(0f, safeWidth)
      val y = (event.y - viewport.top).coerceIn(0f, safeHeight)
      pendingCorner = PageCorner.hit(x, y, safeWidth, safeHeight, cornerTargetSize, settings.mode, settings.eink)
      // A long hold on the blank corner can still start a drag. Keep text selection on the body.
      val overText = null != pendingCorner && gripX in x0..x1 && event.y in y0..(y0 + pageHeight) && null != hit(gripX, event.y)
      detector.setIsLongpressEnabled(null == pendingCorner || overText)
    }
    if (!tracking) {
      return true
    }
    if (MotionEvent.ACTION_POINTER_DOWN == event.actionMasked && !scrolling) {
      cancelDetector(event)
      stopMotion()
      invalidate()
      return true
    }
    // A tap can start a new CURL inside the detector. Only finish a fold the finger was already dragging.
    val draggedFold = cornerFold
    detector.onTouchEvent(event)
    if (MotionEvent.ACTION_UP == event.actionMasked || MotionEvent.ACTION_CANCEL == event.actionMasked) {
      tracking = false
      pendingCorner = null
      if (null != draggedFold && draggedFold === cornerFold) {
        releaseCorner(draggedFold, event)
        return true
      }
      val commit = MotionEvent.ACTION_UP == event.actionMasked
      invalidate()
      if (null == animation && 0 != dragDirection) {
        val next = 0 < dragDirection
        val side = PageCorner.forTurn(next, event.y, height.toFloat())
        val distance = side.inward(event.x - gripX)
        dragDirection = 0
        if (!commit || !side.commits(distance, width.toFloat() / columns, velocityX, flingThreshold) || !turn(next)) {
          slide(0f)
        }
      }
    }
    return true
  }

  private fun cancelDetector(event: MotionEvent) {
    MotionEvent.obtain(event).let {
      it.action = MotionEvent.ACTION_CANCEL
      detector.onTouchEvent(it)
      it.recycle()
    }
  }
}
