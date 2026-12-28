package com.roy.android.reader.modules.reading

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import com.roy.android.reader.data.MimeTypes
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.reading.catalog.CatalogRow
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.speech.SpeechService
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.reader.Selection
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input
import kotlinx.coroutines.launch

class ReadingActivity(private val bookId: String) : BaseActivity<ReadingContract.IView, ReadingPresenter>(bookArgs(bookId)), ReadingContract.IView {
  var initialPosition: Position?
    get() = args.takeIf { it.containsKey(PageArgs.CHAPTER) }?.let { Position(it.getInt(PageArgs.CHAPTER), it.getInt(PageArgs.OFFSET)) }
    set(value) {
      args.let {
        if (null == value) {
          it.remove(PageArgs.CHAPTER)
          it.remove(PageArgs.OFFSET)
        } else {
          it.putInt(PageArgs.CHAPTER, value.chapter)
          it.putInt(PageArgs.OFFSET, value.offset)
        }
      }
    }

  var returnToCover: Boolean
    get() = args.getBoolean(BookOpening.EXTRA_RETURN_TO_COVER)
    set(value) {
      args.putBoolean(BookOpening.EXTRA_RETURN_TO_COVER, value)
    }

  // The shelf snapshot is valid only for this presentation, never a restored stack.
  internal var frameKey: String? = null

  private class ReadingContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : ReadingSurface(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)
  }

  private val views get() = contentView as ReadingContentView
  private val opening by lazy { BookTransition(this) }
  private val notifications by activityResult(ActivityResultContracts.RequestPermission()) {}
  private val texture by activityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { presenter.importTexture(it) }
  }
  private val backPanel = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      presenter.back()
    }
  }
  private val backSelection = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      views.reader.clearTextSelection()
    }
  }
  private val options get() = presenter.options
  private val controls get() = presenter.controls
  private lateinit var panels: ReadingPanels
  private var popup: PopupMenu? = null
  private var boundNovel: Novel? = null
  private var boundConfig: PageConfig? = null
  private var resumed = false
  private var lastInteraction = 0L
  private var lightSetting: Int? = null
  private var paperColor: Int? = null
  private var immersive: Boolean? = null

  override fun createPresenter() = ReadingPresenter(bookId)

  override fun onCreate() {
    super.onCreate()
    setContentView(ReadingContentView(context))
  }

  override fun windowSurface(colors: Palette) = presenter.style.paper

  override fun legacyNavigationColor(surface: Int, darkIcons: Boolean): Int {
    // White navigation icons on Android 7 need a darker backing over light paper.
    return if (darkIcons) { 0x80000000.toInt() } else { Color.TRANSPARENT }
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    val initial = savedInstanceState?.takeIf { it.containsKey(PageArgs.CHAPTER) }?.let {
      Position(it.getInt(PageArgs.CHAPTER), it.getInt(PageArgs.OFFSET))
    } ?: initialPosition
    panels = ReadingPanels(this, views, presenter).apply {
      this.onSpeech = ::speech
      this.onCloseBook = ::closeBook
    }
    // The sheet turns across the whole window. Only the text and controls need safe margins.
    ViewCompat.setOnApplyWindowInsetsListener(views) { root, insets ->
      val edges = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
      val bottom = maxOf(edges.bottom, keyboard.bottom)
      views.let {
        it.reader.setPadding(edges.left, edges.top, edges.right, bottom)
        it.selectionArea.setPadding(edges.left, edges.top, edges.right, bottom)
        val rtl = View.LAYOUT_DIRECTION_RTL == root.layoutDirection
        it.catalogPanel.applyInsets(if (rtl) { 0 } else { edges.left }, edges.top, if (rtl) { edges.right } else { 0 }, bottom)
      }
      panels.applyInsets(edges.left, edges.top, edges.right, bottom)
      insets
    }
    // Register first so the drawer, reading panels and automatic reading keep priority.
    onBackPressedDispatcher.let { dispatcher ->
      dispatcher.addCallback(this) { closeBook() }
      dispatcher.addCallback(this, backPanel)
      dispatcher.addCallback(this, backSelection)
    }
    views.run {
      selectionToolbar.onAction = ::actOnSelection
      catalogPanel.let {
        it.bind(this@ReadingActivity, presenter)
        it.onJump = ::readAt
        it.onCancel = presenter::dismissControls
      }
      reader.let { view ->
        view.percentAt = presenter::percentAt
        view.onLocation = { point ->
          revealIfReady(boundConfig?.style)
          presenter.pageChanged(point, view.atEnd)
          view.readingPercent = presenter.precisePercent()
          if (!position.isPressed) {
            position.value = presenter.percent().coerceIn(0, 100).toFloat()
          }
        }
        view.onInteraction = {
          lastInteraction = SystemClock.elapsedRealtime()
          updateAwake()
        }
        view.onTextSelectionChanged = { selection, first, last ->
          backSelection.isEnabled = null != selection
          if (null == first || null == last) {
            selectionToolbar.hide()
          } else {
            selectionToolbar.show(first, last, options.flag(PreferenceKeys.E_INK))
          }
        }
        view.onError = {
          settleIcons()
          if (!opening.returning && !isFinishing && !isDestroyed) {
            opening.cancel()
            presenter.notice(it)
          }
        }
      }
      position.commitOnRelease { presenter.goToPercent(it) }
      bookmark.setClickAction { toggleBookmark() }
      more.setClickAction { overflow() }
      previous.setClickAction { presenter.goToChapter(-1) }
      next.setClickAction { presenter.goToChapter(1) }
      importPaper.setClickAction { texture.launch(arrayOf(MimeTypes.IMAGE)) }
    }
    if (null == savedInstanceState && returnToCover) {
      prepareOpening()
    }
    presenter.open(initial)
  }

  private fun prepareOpening() {
    val shelf = BookFrames.take(bookId, frameKey) as? BookFrames.Shelf ?: return
    opening.play(shelf, ::bars) { overlay ->
      if (shelf.width != overlay.width || shelf.height != overlay.height) {
        opening.cancel()
        return@play false
      }
      // Wait for the same layout used for the first live frame, including the saved source offset.
      if (!views.reader.pageReady) {
        return@play false
      }
      val color = paperColor ?: return@play false
      val page = BookFrames.page(views, color)
      if (null == page) {
        opening.cancel()
        return@play false
      }
      overlay.prepare(shelf.cover, shelf.bounds, color, page.image)
      true
    }
  }

  private fun closeBook() {
    if (isFinishing || isDestroyed) {
      return
    }
    if (!returnToCover) {
      finish()
      return
    }
    // The book overlay already covers both virtual pages. A second slide would expose the stack.
    if (opening.reverseOpening { finish(animated = false) }) {
      return
    }
    val style = presenter.style
    if (!presenter.failed && BookOpening.canAnimate(host, style)) {
      BookFrames.page(views, style.paper)?.let { page ->
        val result = bookArgs(bookId)
        BookFrames.put(result, page)
        finish(result, animated = false)
        return
      }
    }
    finish(animated = false)
  }

  override fun onOpenFailed() {
    if (!opening.returning) {
      finish(animated = !returnToCover)
    }
  }

  override fun showHeading(title: String) {
    views.title.let {
      if (it.text != title) {
        it.text = title
      }
    }
  }

  override fun showOptions(options: Options, style: ReadingStyle) {
    if (paperColor != style.paper) {
      paperColor = style.paper
      paintWindow(style.paper)
    }
    if (immersive != options.flag(PreferenceKeys.IMMERSIVE, true)) {
      immersive = options.flag(PreferenceKeys.IMMERSIVE, true)
      bars()
    }
    panels.render(options, style)
    views.revealIfReady(boundConfig?.style)
    applyLight()
    syncAuto()
  }

  override fun showControls(state: ReadingControls) {
    backPanel.isEnabled = state.interceptBack
    if (state.interceptBack) {
      views.reader.clearTextSelection()
    }
    if (ReadingPanel.MENU != state.panel) {
      popup?.dismiss()
    }
    syncAuto()
    bars()
    panels.show(state)
  }

  override fun showBookmarks(positions: List<Position>) {
    views.reader.setBookmarks(positions)
  }

  override fun showPage(novel: Novel, config: PageConfig) {
    val previous = boundConfig
    if (boundNovel === novel && previous == config) {
      return
    }
    val modeOnly = boundNovel === novel && null != previous && previous.sameTypesetting(config)
    boundNovel = novel
    boundConfig = config
    if (modeOnly) {
      views.reader.updateTurnMode(config.style.mode)
    } else {
      views.let {
        it.reader.bind(viewLifecycleOwner.lifecycleScope, novel, presenter.position ?: Position(), config.style)
        it.position.value = presenter.percent().coerceIn(0, 100).toFloat()
      }
    }
  }

  override fun moveTo(position: Position) {
    views.reader.jump(position)
  }

  override fun showSpeech(active: Boolean) {
    panels.speechChanged(active)
  }

  override fun showCatalog(title: String, chapters: List<CatalogRow>, current: Int) {
    views.catalogPanel.showChapters(title, chapters, current)
  }

  override fun showCatalogMarks(bookmarks: List<CatalogRow>, thoughts: List<CatalogRow>) {
    views.catalogPanel.showMarks(bookmarks, thoughts)
  }

  override fun showCatalogError() {
    views.catalogPanel.showError()
  }

  private fun overflow() {
    popup?.dismiss()
    popup = PopupMenu(host, views.more).also { menu ->
      menu.inflate(R.menu.reading)
      if (null != views.reader.visibleBookmark) {
        menu.menu.findItem(R.id.add_bookmark).setTitle(R.string.remove_bookmark)
      }
      menu.setOnDismissListener { popup = null }
      menu.setMenuClickAction {
        when (it.itemId) {
          R.id.full_search  -> {
            val chapter = presenter.position?.chapter ?: 0
            presentActivity(SearchActivity(bookId).apply { this.readerChapter = chapter })
          }
          R.id.add_bookmark -> toggleBookmark()
          else              -> return@setMenuClickAction false
        }
        true
      }
      menu.show()
    }
  }

  private fun readAt(point: Position) {
    presenter.let {
      it.dismissControls()
      it.jump(point)
    }
  }

  private fun syncAuto() {
    val state = controls
    views.reader.setAutoReading(state.auto, options.setting(PreferenceKeys.AUTO_INTERVAL), !resumed || state.paused)
    updateAwake()
  }

  private fun updateAwake() {
    val minutes = options.setting(PreferenceKeys.KEEP_AWAKE)
    val active = 0 < minutes && SystemClock.elapsedRealtime() - lastInteraction < minutes * 60000L
    views.reader.keepScreenOn = resumed && ((null != controls.auto && !controls.paused) || 0 > minutes || active)
  }

  private fun updateBattery() {
    val battery = host.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    views.reader.batteryPercent = battery?.takeIf { it in 0..100 } ?: -1
  }

  override fun onReadingTick(refreshBattery: Boolean) {
    updateAwake()
    if (refreshBattery) {
      updateBattery()
    }
  }

  override fun onResume() {
    super.onResume()
    allowPaperBehindNavigation()
    resumed = true
    lastInteraction = SystemClock.elapsedRealtime()
    lightSetting = null
    applyLight()
    updateBattery()
    syncAuto()
    bars()
    presenter.resume()
  }

  override fun onPause() {
    resumed = false
    views.settleIcons()
    popup?.dismiss()
    views.reader.clearTextSelection()
    syncAuto()
    presenter.pause()
    brightness(-1f)
    super.onPause()
  }

  override fun onViewDestroyed() {
    opening.cancel()
    popup?.dismiss()
    panels.release()
    views.selectionToolbar.onAction = null
    views.reader.close()
    super.onViewDestroyed()
  }

  @Suppress("DEPRECATION")
  private fun allowPaperBehindNavigation() {
    // BaseActivity already selects contrasting icons on Android 8 and newer.
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      window.isNavigationBarContrastEnforced = false
    } else if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
      window.navigationBarColor = Color.TRANSPARENT
    }
  }

  private fun bars() {
    if (!resumed) {
      return
    }
    WindowCompat.getInsetsController(window, views).run {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (opening.active || controls.paused || !options.flag(PreferenceKeys.IMMERSIVE, true)) {
        show(WindowInsetsCompat.Type.systemBars())
      } else {
        hide(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  private fun applyLight() {
    val level = options.setting(PreferenceKeys.BRIGHTNESS)
    if (resumed && level != lightSetting) {
      lightSetting = level
      brightness(if (0 > level) { -1f } else { level / 100f })
    }
  }

  private fun brightness(amount: Float) {
    window.let { window ->
      window.attributes = window.attributes.apply { this.screenBrightness = amount }
    }
  }

  override fun onPageResult(result: Any) {
    if (result is Bundle && bookId == result.getString(PageArgs.BOOK) && result.containsKey(PageArgs.CHAPTER)) {
      readAt(Position(result.getInt(PageArgs.CHAPTER), result.getInt(PageArgs.OFFSET)))
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val up = KeyEvent.KEYCODE_VOLUME_UP == event.keyCode
    if (resumed && (up || KeyEvent.KEYCODE_VOLUME_DOWN == event.keyCode)) {
      val automatic = null != controls.auto
      if (automatic || (!controls.paused && options.flag(PreferenceKeys.VOLUME_KEYS, true))) {
        if (!opening.active && KeyEvent.ACTION_DOWN == event.action) {
          if (automatic) {
            presenter.speed(up)
          } else {
            views.reader.turn(!up)
          }
        }
        return true
      }
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    presenter.position?.let {
      outState.let { state ->
        state.putInt(PageArgs.CHAPTER, it.chapter)
        state.putInt(PageArgs.OFFSET, it.offset)
      }
    }
    super.onSaveInstanceState(outState)
  }

  private fun toggleBookmark() {
    val reader = views.reader
    if (!reader.pageReady) {
      return
    }
    val position = reader.visibleBookmark
    if (null == position) {
      reader.excerpt()?.let { annotate(it, SelectionAction.BOOKMARK) }
      return
    }
    presenter.removeBookmark(position)
  }

  private fun actOnSelection(action: SelectionAction) {
    val selection = views.reader.textSelection ?: return
    views.reader.clearTextSelection()
    when (action) {
      SelectionAction.COPY  -> copyText(selection.text)
      SelectionAction.SHARE -> shareText(selection.text)
      else                  -> annotate(selection, action)
    }
  }

  private fun copyText(text: String) {
    try {
      val clipboard = requireNotNull(host.getSystemService(ClipboardManager::class.java))
      clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
      if (Build.VERSION_CODES.TIRAMISU > Build.VERSION.SDK_INT) {
        presenter.notice(getString(R.string.selection_copied))
      }
    } catch (x: Throwable) {
      if (x !is RuntimeException) {
        throw x
      }
      presenter.notice(getString(R.string.selection_copy_failed))
    }
  }

  private fun shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
      this.type = ClipDescription.MIMETYPE_TEXT_PLAIN
      this.putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
      host.startActivity(Intent.createChooser(send, getString(R.string.selection_share)))
    } catch (x: Throwable) {
      if (x !is ActivityNotFoundException && x !is SecurityException) {
        throw x
      }
      presenter.notice(getString(R.string.selection_share_unavailable))
    }
  }

  private fun annotate(selection: Selection, action: SelectionAction) {
    if (selection.text.isBlank()) {
      return
    }
    viewLifecycleOwner.lifecycleScope.launch {
      var color = 0
      var content = ""
      if (SelectionAction.BOOKMARK != action) {
        val index = host.choose(viewLifecycleOwner, getString(R.string.annotation_color), resources.getStringArray(R.array.marker_names).toList(), colors = markerColors)
        color = markerColors.getOrNull(index) ?: return@launch
        if (SelectionAction.NOTE == action) {
          content = host.input(getString(R.string.notes), "", 6) ?: return@launch
        }
      }
      presenter.annotate(selection, content, color)
    }
  }

  private fun speech() {
    val point = presenter.position ?: return
    if (null != SpeechService.spoken.value) {
      host.stopService(Intent(host, SpeechService::class.java))
    } else {
      if (33 <= Build.VERSION.SDK_INT) {
        notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
      }
      val intent = Intent(host, SpeechService::class.java)
        .putExtra(PageArgs.BOOK, bookId).putExtra(PageArgs.CHAPTER, point.chapter).putExtra(PageArgs.OFFSET, point.offset)
      ContextCompat.startForegroundService(host, intent)
    }
    presenter.dismissControls()
  }
}
