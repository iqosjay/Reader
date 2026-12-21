package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Color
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
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ThemeActivity : BaseActivity<ThemeContract.IView, ThemePresenter>(), ThemeContract.IView {
  private val content get() = contentView as ThemeContentView
  private val adapter = ThemePaletteAdapter(::createTheme, ::manageTheme, ::selectTheme)
  private var dialog: Job? = null

  private fun createTheme() {
    if (canChangeTheme()) {
      presentActivity(ThemeEditorActivity())
    }
  }

  private fun manageTheme(choice: ThemeChoice) {
    val id = choice.id ?: return
    if (!canChangeTheme()) {
      return
    }
    dialog = viewLifecycleOwner.lifecycleScope.launch {
      val actions = listOf(getString(R.string.edit), getString(R.string.delete))
      when (host.choose(viewLifecycleOwner, choice.name, actions)) {
        0 -> presentActivity(ThemeEditorActivity(id))
        1 -> {
          if (host.confirm(getString(R.string.delete), getString(R.string.theme_remove, choice.name))) {
            presenter.remove(id)
          }
        }
      }
    }
  }

  private fun selectTheme(choice: ThemeChoice, swatch: View) {
    if (!canChangeTheme()) {
      return
    }
    content.let { views ->
      views.themePalette.stopScroll()
      views.reveal.start(views.origin(swatch, useTouch = true), animationsEnabled(), swatch, { renderPreview(choice) }) {
        if (isResumed && !isFinishing) {
          presenter.select(choice)
        }
      }
    }
  }

  override fun createPresenter() = ThemePresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(ThemeContentView(context))
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    useActionbar(content.barSlot, getString(R.string.theme))
    bindMode(repo.options.value.palette(host).dark)
    adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    val config = resources.configuration
    val columns = (config.screenWidthDp / (76f * config.fontScale.coerceAtLeast(1f))).toInt().coerceIn(2, 4)
    val grid = GridLayoutManager(context, columns).also { manager ->
      manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
        override fun getSpanSize(position: Int) = if (adapter.isPreset(position)) { 1 } else { manager.spanCount }
      }
    }
    content.themePalette.let {
      it.layoutManager = grid
      it.itemAnimator = null
    }
  }

  private fun bindMode(dark: Boolean) {
    content.let {
      it.dark = dark
      it.modeIcon.sunFraction = if (dark) { 1f } else { 0f }
    }
    val description = if (dark) { R.string.theme_mode_switch_light } else { R.string.theme_mode_switch_dark }
    actionbar.action(R.id.theme_mode, content.modeIcon, getString(description), ::chooseMode) { button ->
      if (canChangeTheme()) {
        switchMode(AppearanceMode.toggle(content.dark), button)
      }
    }
  }

  private fun canChangeTheme() = isResumed && !isFinishing && !content.reveal.active && !(dialog?.isActive ?: false)

  private fun chooseMode(button: View) {
    if (!canChangeTheme()) {
      return
    }
    dialog = viewLifecycleOwner.lifecycleScope.launch {
      val modes = AppearanceMode.entries
      val selected = host.choose(viewLifecycleOwner, getString(R.string.appearance_mode), modes.map { getString(it.label) }, modes.indexOf(presenter.mode))
      val next = modes.getOrNull(selected) ?: return@launch
      if (isResumed && !isFinishing && !content.reveal.active && next != presenter.mode) {
        switchMode(next, button)
      }
    }
  }

  private fun switchMode(next: AppearanceMode, button: View) {
    val colors = presenter.preview(next)
    val page = content
    if (colors.dark == page.dark) {
      // Changing to system mode can leave the actual appearance unchanged.
      presenter.selectMode(next)
      return
    }
    page.themePalette.stopScroll()
    val center = page.origin(button, useTouch = false)
    page.reveal.start(center, animationsEnabled(), null, {
      renderModePreview(colors)
    }) {
      if (isResumed && !isFinishing) {
        presenter.selectMode(next)
      }
    }
  }

  internal fun renderModePreview(colors: Palette): ThemePreviewLayer {
    val label = actionbar.subtitle ?: ""
    val icons = mutableListOf(content.modeIcon)
    fun layer(palette: Palette): FrameLayout {
      val icon = DayNightDrawable(content.dark)
      icons.add(icon)
      val preview = previewChrome(palette, label, icon)
      adapter.addPreviewRows(preview, content.themePalette, palette, changingMode = true)
      return preview
    }
    // Keep the dark layer on top so it expands at night and retracts on the way back to daylight.
    val reverse = !colors.dark
    val from = if (reverse) {
      val current = repo.options.value.palette(host)
      OutgoingTheme(layer(current), current.background)
    } else {
      null
    }
    val easing = themeEasing(reverse)
    // Drawables in detached reveal layers cannot start their own animators. Drive all copies with the same clock.
    return ThemePreviewLayer(layer(colors), colors.action, backgroundColor = colors.background, reverseFrom = from) { elapsed ->
      val fraction = easing.getInterpolation((elapsed / 240f).coerceIn(0f, 1f))
      val sun = if (colors.dark) { fraction } else { 1f - fraction }
      icons.forEach { it.sunFraction = sun }
    }
  }

  override fun showThemes(choices: List<ThemeChoice>, selected: ThemeChoice?, label: String, colors: Palette) {
    actionbar.subtitle = label
    adapter.render(choices, selected, colors)
    content.themePalette.let {
      if (null == it.adapter) {
        it.adapter = adapter
      }
    }
  }

  override fun onPalette(colors: Palette) {
    if (colors.dark != content.dark) {
      bindMode(colors.dark)
    }
    content.let {
      it.backdrop.setBackgroundColor(colors.background)
      it.themePalette.setEmptyColors(colors.text, colors.muted)
    }
  }

  internal fun renderPreview(choice: ThemeChoice): ThemePreviewLayer {
    val colors = presenter.preview(choice)
    val layer = previewChrome(colors, choice.name, DayNightDrawable(colors.dark))
    val check = adapter.addPreviewRows(layer, content.themePalette, colors, choice)
    val waveColor = if (Color.WHITE == choice.primary) { colors.action } else { choice.primary }
    return ThemePreviewLayer(layer, waveColor, check, colors.background)
  }

  private fun previewChrome(colors: Palette, label: CharSequence, icon: DayNightDrawable): FrameLayout {
    val page = content
    val layer = FrameLayout(context).apply { this.layoutDirection = page.layoutDirection }
    val backdrop = page.backdrop
    val surface = windowSurface(colors)
    fun edge(left: Int, top: Int, width: Int, height: Int) {
      if (0 < width && 0 < height) {
        val strip = View(context).apply { this.setBackgroundColor(surface) }
        layer.addView(strip, previewBounds(left, top, width, height))
      }
    }
    edge(0, 0, page.width, backdrop.top)
    edge(0, backdrop.bottom, page.width, page.height - backdrop.bottom)
    edge(0, backdrop.top, backdrop.left, backdrop.height)
    edge(backdrop.right, backdrop.top, page.width - backdrop.right, backdrop.height)

    val bar = actionbar.createPreview(context, label, colors.brand, colors.onBrand, icon)
    val slot = page.barSlot
    layer.addView(bar, previewBounds(backdrop.left + slot.left, backdrop.top + slot.top, slot.width, slot.height))
    return layer
  }

  override fun onPause() {
    dialog?.cancel()
    dialog = null
    content.reveal.cancel()
    super.onPause()
  }

  override fun onViewDestroyed() {
    content.let { views ->
      views.reveal.cancel()
      views.themePalette.adapter = null
    }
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
    var dark = false
    val modeIcon = DayNightDrawable(false)
    private val backgroundReveal = FrameLayout(context).apply {
      this.visibility = INVISIBLE
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    val reveal = ThemeReveal(revealSurface, backgroundReveal) {
      modeIcon.sunFraction = if (dark) { 1f } else { 0f }
    }
    private var tap: Point? = null

    val barSlot = FrameLayout(context)
    val themePalette = RecyclerListView(context).apply {
      this.id = R.id.theme_palette
      this.background = null
      this.clipToPadding = false
      this.isVerticalScrollBarEnabled = true
      val inset = 16.dpi
      this.setPadding(inset, inset, inset, inset)
    }

    init {
      clipToPadding = false
      val barHeight = 56.dpi
      backdrop.addView(backgroundReveal, MATCH_PARENT, MATCH_PARENT)
      backdrop.addView(barSlot, MATCH_PARENT, barHeight)
      addView(backdrop, MATCH_PARENT, MATCH_PARENT)
      addView(themePalette, LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
        this.topMargin = barHeight
      })
      addView(revealSurface, MATCH_PARENT, MATCH_PARENT)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
      val moved = reveal.active && (backdrop.left != paddingLeft || backdrop.top != paddingTop ||
        backdrop.right != width - paddingRight || backdrop.bottom != height - paddingBottom)
      if (moved) {
        reveal.cancel()
      }
      super.onLayout(changed, left, top, right, bottom)
      // Only the reveal extends under the system bars. Its origin stays in page coordinates.
      revealSurface.layout(0, 0, width, height)
    }

    override fun onDetachedFromWindow() {
      reveal.cancel()
      super.onDetachedFromWindow()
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
      val up = if (MotionEvent.ACTION_UP == event.actionMasked) {
        Point(event.x.roundToInt(), event.y.roundToInt())
      } else {
        null
      }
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

    fun origin(anchor: View, useTouch: Boolean): Point {
      val bounds = Rect()
      anchor.getDrawingRect(bounds)
      offsetDescendantRectToMyCoords(anchor, bounds)
      return tap?.takeIf { useTouch && bounds.contains(it.x, it.y) } ?: Point(bounds.centerX(), bounds.centerY())
    }
  }
}
