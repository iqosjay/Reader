package com.roy.android.reader.modules.reading

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.TooltipCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.slider.TickVisibilityMode
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.modules.reading.catalog.CatalogDrawerLayout
import com.roy.android.reader.modules.reading.catalog.CatalogPanel
import com.roy.android.reader.modules.theme.ThemeReveal
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.reader.ReaderView
import com.roy.android.reader.reader.ReadingStyle

internal open class ReadingSurface(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val bookmarkDrawable = BookmarkDrawable()
  private val dayNightDrawable = DayNightDrawable()
  private val nightReveal = ThemeReveal(this)
  private val revealTimeout = Runnable { settleIcons() }
  private var pendingStyle: ReadingStyle? = null
  private var nightMode = false
  private var iconMotion = false

  val reader = ReaderView(context).apply {
    this.id = R.id.reader
    this.isClickable = true
    this.contentDescription = context.getString(R.string.reader_hint)
  }
  val warm = View(context).apply {
    this.id = R.id.warm
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    this.visibility = GONE
  }
  val outside = View(context).apply {
    this.id = R.id.outside
    this.isClickable = true
    this.isFocusable = true
    this.contentDescription = context.getString(R.string.resume_reading)
    this.visibility = GONE
  }
  val catalogPanel = CatalogPanel(context).apply {
    this.id = R.id.catalog_panel
    this.isClickable = true
    this.visibility = INVISIBLE
  }
  val selectionToolbar = SelectionToolbar(context).apply {
    this.id = R.id.selection_toolbar
    this.elevation = 6.dpf
    this.visibility = GONE
  }
  val selectionArea = FrameLayout(context).apply {
    this.id = R.id.selection_area
    this.addView(selectionToolbar, WRAP_CONTENT, WRAP_CONTENT)
  }

  val back = backButton(R.id.back)
  val title = label(R.id.title).also {
    it.maxLines = 1
    it.textSize = 22f
    (it.layoutParams as LinearLayout.LayoutParams).marginStart = 16.dpi
  }
  val bookmark = ImageView(context).apply {
    this.id = R.id.bookmark
    this.layoutParams = LinearLayout.LayoutParams(48.dpi, 48.dpi)
    this.scaleType = ImageView.ScaleType.CENTER
    this.setImageDrawable(bookmarkDrawable)
    this.readingRipple(borderless = true)
  }
  val more = icon(R.id.more, R.string.icon_more, R.string.book_options)
  val topSheet = FrameLayout(context).also { sheet ->
    sheet.id = R.id.top
    sheet.isClickable = true
    sheet.visibility = INVISIBLE
    sheet.elevation = 3.dpf
    sheet.outlineProvider = ViewOutlineProvider.BOUNDS
    val row = context.readingRow(back, title, bookmark, more)
    row.setPaddingRelative(8.dpi, 0, 8.dpi, 0)
    sheet.addView(row, LayoutParams(MATCH_PARENT, 64.dpi))
  }

  val previous = chapterButton(R.id.previous, R.string.icon_skip_previous, R.string.prev_chapter)
  val position = slider(R.id.position, R.string.progress, 100)
  val next = chapterButton(R.id.next, R.string.icon_skip_next, R.string.next_chapter)
  val catalog = tool(R.id.catalog, toolIcon(R.id.catalog_icon, R.string.icon_list), toolLabel(R.id.catalog_label, R.string.contents))
  val light = tool(R.id.light, toolIcon(R.id.light_icon, R.string.icon_light), toolLabel(R.id.light_label, R.string.reader_light))
  val nightIcon = ImageView(context).apply {
    this.id = R.id.night_icon
    this.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, 32.dpi)
    this.scaleType = ImageView.ScaleType.CENTER
    this.setImageDrawable(dayNightDrawable)
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }
  val nightLabel = toolLabel(R.id.night_label, R.string.reader_night)
  val night = tool(R.id.night, nightIcon, nightLabel)
  val settings = tool(R.id.settings, toolIcon(R.id.settings_icon, R.string.icon_settings), toolLabel(R.id.settings_label, R.string.settings))
  val bottomSheet = sheet(R.id.bottom, context.readingRow(previous, position, next), context.readingRow(catalog, light, night, settings))

  val dimmer = icon(R.id.dimmer, R.string.icon_dim, R.string.reader_dim)
  val brightness = slider(R.id.brightness, R.string.brightness, 19)
  val brighter = icon(R.id.brighter, R.string.icon_light, R.string.reader_bright)
  val systemLight = MaterialCheckBox(context).apply {
    this.id = R.id.system_light
    this.isSaveEnabled = false
    this.textSize = 14f
    this.minHeight = 48.dpi
    this.maxLines = 2
    this.ellipsize = TextUtils.TruncateAt.END
    this.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    this.setText(R.string.follow_system)
  }
  val eyeCare = MaterialSwitch(context).apply {
    this.id = R.id.eye_care
    this.isSaveEnabled = false
    this.textSize = 14f
    this.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, 48.dpi)
    this.setText(R.string.eye_care)
  }
  val brightnessPanel = sheet(
    R.id.brightness_panel,
    context.readingRow(dimmer, brightness, brighter),
    context.readingRow(systemLight, eyeCare).also { it.setPaddingRelative(12.dpi, 0, 12.dpi, 0) }
  )

  val pages = ViewPager2(context).apply {
    this.id = R.id.pages
    this.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 152.dpi)
  }
  val firstDot = dot(R.id.first_dot)
  val secondDot = dot(R.id.second_dot)
  val settingsPanel = sheet(
    R.id.settings_panel, pages,
    context.readingRow(firstDot, secondDot).apply {
      this.minimumHeight = 24.dpi
      this.gravity = Gravity.CENTER
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    },
    bottomPadding = 4
  )

  val spacingBack = backButton(R.id.spacing_back)
  val spacingReset = context.readingAction(R.id.spacing_reset, R.string.reset)
  val spacingOptions = RecyclerListView(context).apply {
    this.id = R.id.spacing_options
    this.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
  }
  val spacingPanel = sheet(
    R.id.spacing_panel,
    context.readingRow(spacingBack, label(text = R.string.reader_spacing), spacingReset),
    spacingOptions
  )

  val themeBack = backButton(R.id.theme_back)
  val themeRestore = context.readingAction(R.id.theme_restore, R.string.reader_restore)
  val inks = swatches(R.id.inks)
  val papers = swatches(R.id.papers)
  val parchment = context.readingAction(R.id.parchment, R.string.parchment).also { button ->
    (button.layoutParams as LinearLayout.LayoutParams).let {
      it.marginStart = 8.dpi
      it.marginEnd = 8.dpi
    }
    button.minWidth = 128.dpi
    button.setPaddingRelative(16.dpi, button.paddingTop, 16.dpi, button.paddingBottom)
    button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
    button.iconSize = 18.dpi
  }
  val importPaper = icon(R.id.import_paper, R.string.icon_add, R.string.paper_image)
  val themePanel = sheet(
    R.id.theme_panel,
    context.readingRow(themeBack, label(text = R.string.reader_theme), themeRestore),
    ScrollView(context).also {
      it.addView(context.readingColumn(
        swatchLabel(R.string.reader_ink), inks,
        swatchLabel(R.string.reader_paper), papers,
        context.readingRow(parchment, importPaper)
      ), MATCH_PARENT, WRAP_CONTENT)
    }
  )

  val speed = label(R.id.speed).also { it.textSize = 14f }
  val scroll = context.readingAction(R.id.scroll, R.string.reader_scroll)
  val cover = context.readingAction(R.id.cover, R.string.reader_cover)
  val slower = context.readingOption(R.id.slower, R.string.reader_slower, 14)
  val faster = context.readingOption(R.id.faster, R.string.reader_faster, 14)
  val stopAuto = context.readingRow(
    toolIcon(NO_ID, R.string.icon_power),
    toolLabel(NO_ID, R.string.reader_exit_auto).also {
      it.textSize = 14f
      (it.layoutParams as LinearLayout.LayoutParams).marginStart = 8.dpi
    }
  ).apply {
    this.id = R.id.stop_auto
    this.gravity = Gravity.CENTER
    this.readingRipple()
  }
  val speedPanel = sheet(
    R.id.speed_panel, context.readingRow(speed, scroll, cover), context.readingRow(slower, faster), stopAuto,
    horizontalPadding = 16
  )
  val bottomArea = FrameLayout(context).also {
    it.id = R.id.bottom_area
    it.addView(bottomSheet)
    it.addView(brightnessPanel)
    it.addView(settingsPanel)
    it.addView(spacingPanel)
    it.addView(themePanel)
    it.addView(speedPanel)
  }

  init {
    val surface = FrameLayout(context).also {
      it.addView(reader)
      it.addView(warm)
      it.addView(outside)
      it.addView(topSheet, MATCH_PARENT, WRAP_CONTENT)
      it.addView(bottomArea)
      it.addView(selectionArea)
    }
    val drawer = CatalogDrawerLayout(context).also {
      it.isSaveEnabled = false
      it.addView(surface, DrawerLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
      it.addView(catalogPanel, DrawerLayout.LayoutParams(320.dpi, MATCH_PARENT, Gravity.START))
    }
    addView(drawer)
    renderBookmark(false)
    reader.onBookmarkChanged = ::renderBookmark
  }

  private fun renderBookmark(present: Boolean) {
    bookmark.let {
      it.isSelected = present
      it.contentDescription = context.getString(if (present) { R.string.remove_bookmark } else { R.string.add_bookmark })
      bookmarkDrawable.setActive(present, canAnimate(it))
      TooltipCompat.setTooltipText(it, it.contentDescription)
    }
  }

  private fun canAnimate(icon: View) = iconMotion && icon.isShown && icon.isLaidOut && ReaderMotion.enabled(context)

  fun captureNight(tint: Int) {
    if (nightReveal.waiting || !reader.pageReady || !canAnimate(nightIcon)) {
      return
    }
    nightReveal.capture(nightIcon, tint, retract = nightMode)
    if (nightReveal.waiting) {
      // A failed or superseded layout must never leave a screenshot covering the reader.
      postDelayed(revealTimeout, 1500L)
    }
  }

  fun renderNight(dark: Boolean, style: ReadingStyle) {
    nightMode = dark
    nightLabel.setText(if (dark) { R.string.reader_day } else { R.string.reader_night })
    night.let {
      it.isEnabled = !style.eink
      it.alpha = if (style.eink) { .48f } else { 1f }
    }
    if (style.eink) {
      settleIcons()
    } else if (nightReveal.waiting) {
      pendingStyle = style
    } else {
      dayNightDrawable.setActive(dark, canAnimate(nightIcon))
    }
    iconMotion = !style.eink
  }

  fun revealIfReady(loaded: ReadingStyle?) {
    val target = pendingStyle ?: return
    // Options and pagination arrive on separate flows. A ready page can still have the old paper.
    if (null == loaded || !reader.pageReady || loaded.paper != target.paper || loaded.ink != target.ink || loaded.texture != target.texture) {
      return
    }
    pendingStyle = null
    removeCallbacks(revealTimeout)
    nightReveal.play {
      dayNightDrawable.setActive(nightMode, canAnimate(nightIcon))
    }
  }

  fun settleIcons() {
    removeCallbacks(revealTimeout)
    pendingStyle = null
    nightReveal.cancel()
    dayNightDrawable.setActive(nightMode, false)
    bookmarkDrawable.jumpToCurrentState()
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    settleIcons()
  }

  override fun onDetachedFromWindow() {
    settleIcons()
    super.onDetachedFromWindow()
  }

  private fun icon(@IdRes id: Int, @StringRes glyph: Int, @StringRes description: Int) = context.readingGlyph(id, glyph).also {
    it.layoutParams = LinearLayout.LayoutParams(48.dpi, 48.dpi)
    it.readingRipple(borderless = true)
    it.contentDescription = context.getString(description)
    TooltipCompat.setTooltipText(it, it.contentDescription)
  }

  private fun backButton(@IdRes id: Int) = icon(id, R.string.icon_back, R.string.back)

  private fun chapterButton(@IdRes id: Int, @StringRes glyph: Int, @StringRes description: Int) = icon(id, glyph, description).also {
    it.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24.dpf)
    it.includeFontPadding = false
  }

  private fun slider(@IdRes id: Int, @StringRes description: Int, limit: Int) = Slider(context).also {
    it.id = id
    it.layoutParams = LinearLayout.LayoutParams(0, 48.dpi, 1f)
    it.isSaveEnabled = false
    it.valueTo = limit.toFloat()
    it.stepSize = 1f
    it.tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
    it.contentDescription = context.getString(description)
  }

  private fun label(@IdRes id: Int = NO_ID, @StringRes text: Int = 0) = context.readingText(id, text, 16).also {
    it.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    it.maxLines = 2
    it.ellipsize = TextUtils.TruncateAt.END
  }

  private fun toolIcon(@IdRes id: Int, @StringRes glyph: Int) = context.readingGlyph(id, glyph).also {
    it.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, 32.dpi)
    it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
  }

  private fun toolLabel(@IdRes id: Int, @StringRes text: Int) = context.readingText(id, text, 12).also {
    it.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
    it.gravity = Gravity.CENTER
  }

  private fun tool(@IdRes id: Int, icon: View, label: TextView) = context.readingColumn(icon, label).also {
    it.id = id
    it.layoutParams = LinearLayout.LayoutParams(0, 72.dpi, 1f)
    it.gravity = Gravity.CENTER
    it.readingRipple()
  }

  private fun sheet(@IdRes id: Int, vararg rows: View, horizontalPadding: Int = 8, bottomPadding: Int = 8) = LinearLayout(context).also { panel ->
    panel.id = id
    panel.layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM)
    panel.elevation = 3.dpf
    panel.clipToOutline = true
    panel.outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: android.graphics.Outline) {
        // The sheet meets the window edge. Only its upper corners are exposed.
        outline.setRoundRect(0, 0, view.width, view.height + 28.dpi, 28.dpf)
      }
    }
    panel.visibility = INVISIBLE
    panel.orientation = LinearLayout.VERTICAL
    panel.isClickable = true
    panel.setPaddingRelative(horizontalPadding.dpi, 8.dpi, horizontalPadding.dpi, bottomPadding.dpi)
    rows.forEach { panel.addView(it) }
  }

  private fun dot(@IdRes id: Int) = View(context).also {
    it.id = id
    val margin = 4.dpi
    it.layoutParams = LinearLayout.LayoutParams(6.dpi, 6.dpi).also { params ->
      params.setMargins(margin, margin, margin, margin)
    }
  }

  private fun swatches(@IdRes id: Int) = RecyclerListView(context).also {
    it.id = id
    it.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 96.dpi)
  }

  private fun swatchLabel(@StringRes text: Int) = toolLabel(NO_ID, text).also {
    val margin = 8.dpi
    (it.layoutParams as LinearLayout.LayoutParams).setMargins(margin, margin, margin, margin)
  }
}
