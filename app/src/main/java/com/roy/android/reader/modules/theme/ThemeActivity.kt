package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.os.Bundle
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.paint
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class ThemeActivity : BaseActivity<ThemeContract.IView, ThemePresenter>(), ThemeContract.IView {
  private val content get() = contentView as ThemeContentView
  private val adapter = ThemePaletteAdapter { color, swatch ->
    if (isResumed && !isFinishing && !content.reveal.active) {
      content.themePalette.stopScroll()
      content.reveal.start(color, content.origin(swatch), animationsEnabled()) {
        if (isResumed && !isFinishing) {
          presenter.select(color)
        }
      }
    }
  }
  private lateinit var grid: GridLayoutManager
  private var scrollToSelection = false

  override fun createPresenter() = ThemePresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(ThemeContentView(context))
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    scrollToSelection = null == savedInstanceState
    content.bar.let {
      it.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
      it.inflateMenu(R.menu.theme)
      it.onMenuItemClick = menuClick@{ item ->
        if (content.reveal.active) {
          return@menuClick true
        }
        when (item.itemId) {
          R.id.mode  -> viewLifecycleOwner.lifecycleScope.launch { host.chooseSetting(PreferenceKeys.THEME_MODE, viewLifecycleOwner) }
          R.id.reset -> {
            scrollToSelection = true
            presenter.reset()
          }
        }
        true
      }
    }
    adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    grid = GridLayoutManager(context, 4).also { manager ->
      manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
        override fun getSpanSize(position: Int) = if (adapter.isHeading(position)) grid.spanCount else 1
      }
    }
    content.themePalette.let {
      it.layoutManager = grid
      it.itemAnimator = null
    }
  }

  override fun showEntries(entries: List<ThemePaletteEntry>) {
    adapter.updateItems(entries)
    content.themePalette.let {
      if (null == it.adapter) {
        it.adapter = adapter
      }
    }
  }

  override fun showSelection(index: Int, label: String, textColor: Int) {
    content.bar.setSubtitle(label)
    adapter.updateSelection(index, textColor)
    if (scrollToSelection) {
      scrollToSelection = false
      val heading = (index downTo 0).firstOrNull { adapter.isHeading(it) } ?: 0
      grid.scrollToPositionWithOffset(heading, 0)
    }
  }

  override fun onPalette(colors: Palette) {
    content.let {
      it.bar.paint(colors)
      it.backdrop.setBackgroundColor(colors.background)
      it.themePalette.setEmptyColors(colors.text, colors.muted)
    }
    presenter.updateSelection(colors)
  }

  override fun onPause() {
    content.reveal.cancel()
    super.onPause()
  }

  override fun onViewDestroyed() {
    content.reveal.cancel()
    content.themePalette.adapter = null
    super.onViewDestroyed()
  }

  private class ThemeContentView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : FrameLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val backdrop = FrameLayout(context)
    private val revealSurface = FrameLayout(context).apply {
      this.id = R.id.theme_reveal_surface
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    val reveal = ThemeReveal(revealSurface)
    private var tap: Point? = null

    val bar = Actionbar(context).apply {
      this.id = R.id.bar
      setTitle(context.getString(R.string.theme))
    }
    val themePalette = RecyclerListView(context).apply {
      this.id = R.id.theme_palette
      this.background = null
      this.clipToPadding = false
      this.isVerticalScrollBarEnabled = true
      val inset = 16.dpi
      setPadding(inset, 0, inset, inset)
    }

    init {
      clipToPadding = false
      val barHeight = 56.dpi
      backdrop.addView(bar, MATCH_PARENT, barHeight)
      addView(backdrop, MATCH_PARENT, MATCH_PARENT)
      addView(revealSurface, MATCH_PARENT, MATCH_PARENT)
      addView(themePalette, LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
        this.topMargin = barHeight
      })
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
      super.onLayout(changed, left, top, right, bottom)
      // Only the reveal extends under the system bars. Its origin stays in page coordinates.
      revealSurface.layout(0, 0, width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      reveal.cancel()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
      if (reveal.active) {
        return true
      }
      // Capture in the full page's coordinates, including insets and the scrolled grid.
      val up = if (MotionEvent.ACTION_UP == event.actionMasked) Point(event.x.roundToInt(), event.y.roundToInt()) else null
      tap = up
      val handled = super.dispatchTouchEvent(event)
      if (null != up) {
        // View may post performClick. A later keyboard click must not reuse this touch.
        post {
          if (tap === up) {
            tap = null
          }
        }
      }
      return handled
    }

    fun origin(swatch: View): Point {
      val bounds = Rect()
      swatch.getDrawingRect(bounds)
      offsetDescendantRectToMyCoords(swatch, bounds)
      return tap?.takeIf { bounds.contains(it.x, it.y) } ?: Point(bounds.centerX(), bounds.centerY())
    }
  }
}
