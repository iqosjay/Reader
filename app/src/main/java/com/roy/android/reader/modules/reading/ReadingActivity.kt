package com.roy.android.reader.modules.reading

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.SeekBar
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.util.ViewUtils.setMenuClickAction
import com.roy.android.reader.database.Mark
import com.roy.android.reader.databinding.ActivityReadingBinding
import com.roy.android.reader.modules.ReaderActivity
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.modules.settings.readingStyle
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.speech.SpeechService
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.reader.Highlight
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.reader.Selection
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class PageConfig(val style: ReadingStyle, val fontRevision: String, val textureRevision: String) {
  fun sameTypesetting(other: PageConfig) = fontRevision == other.fontRevision && textureRevision == other.textureRevision &&
    style.copy(mode = other.style.mode) == other.style
}

class ReadingActivity : ReaderActivity<ReadingViewModel, ActivityReadingBinding>() {
  override val layout = R.layout.activity_reading
  override val model = ReadingViewModel::class.java

  private val id by lazy { intent.getStringExtra("book").orEmpty() }
  private val returnToCover by lazy { intent.getBooleanExtra(BookOpening.EXTRA_RETURN_TO_COVER, false) }
  private val opening = BookTransition(this)
  private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
  private val texture = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.let { repo.asset(it, "texture", viewModel.previousTheme?.text("texture").orEmpty()) }
  }
  private val location = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    val data = result.data
    if (RESULT_OK == result.resultCode && null != data && id == data.getStringExtra("book")) {
      readAt(Position(data.getIntExtra("chapter", 0), data.getIntExtra("offset", 0)))
    }
  }
  private val backPanel = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      viewModel.controls.value = controls.back()
    }
  }
  private val backSelection = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      binding.reader.clearTextSelection()
    }
  }
  private var bookmarks = emptyList<Mark>()
  private val options get() = repo.options.value
  private val controls get() = viewModel.controls.value
  private lateinit var panels: ReadingPanels
  private var popup: PopupMenu? = null
  private var boundNovel: Novel? = null
  private var boundConfig: PageConfig? = null
  private var resumed = false
  private var lastInteraction = 0L
  private var session = 0L
  private var lastSave = 0L
  private var lightSetting: Int? = null
  private var paperColor: Int? = null
  private var immersive: Boolean? = null

  override fun windowSurface(colors: Palette) = repo.readingStyle(options).paper

  override fun legacyNavigationColor(surface: Int, darkIcons: Boolean): Int {
    // White navigation icons on Android 7 need a darker backing over light paper.
    return if (darkIcons) 0x80000000.toInt() else Color.TRANSPARENT
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    allowPaperBehindNavigation()
    val state = savedInstanceState ?: intent.extras
    if (null == viewModel.position && null != state && state.containsKey("chapter")) {
      viewModel.position = Position(state.getInt("chapter"), state.getInt("offset"))
    }
    panels = ReadingPanels(this, binding, viewModel, ::speech, ::closeBook)
    // The sheet turns across the whole window. Only the text and controls need safe margins.
    ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
      val edges = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
      val bottom = maxOf(edges.bottom, keyboard.bottom)
      binding.let {
        it.reader.setPadding(edges.left, edges.top, edges.right, bottom)
        it.selectionArea.setPadding(edges.left, edges.top, edges.right, bottom)
        val rtl = View.LAYOUT_DIRECTION_RTL == root.layoutDirection
        it.catalogPanel.setPadding(if (rtl) 0 else edges.left, edges.top, if (rtl) edges.right else 0, bottom)
      }
      panels.applyInsets(edges.left, edges.top, edges.right, bottom)
      insets
    }
    if (returnToCover) {
      // Register first so the drawer, reading panels and automatic reading keep priority.
      onBackPressedDispatcher.addCallback(this) { closeBook() }
    }
    onBackPressedDispatcher.addCallback(this, backPanel)
    onBackPressedDispatcher.addCallback(this, backSelection)
    binding.run {
      vm = viewModel
      selectionToolbar.onAction = ::actOnSelection
      catalogPanel.bind(this@ReadingActivity, id, ::readAt) { viewModel.controls.value = ReadingControls() }
      reader.let { view ->
        view.percentAt = viewModel::percentAt
        view.onBookmarkChanged = { present ->
          viewModel.bookmarked.value = present
          TooltipCompat.setTooltipText(bookmark, getString(if (present) R.string.remove_bookmark else R.string.add_bookmark))
        }
        view.onLocation = { point ->
          viewModel.novel.value?.let { viewModel.locate(point, it, true) }
          viewModel.finished = view.atEnd
          view.readingPercent = viewModel.precisePercent()
          if (!position.isPressed) {
            position.progress = viewModel.percent()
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
            selectionToolbar.show(first, last, options.flag("eink"))
          }
        }
        view.onError = {
          if (!opening.returning && !isFinishing && !isDestroyed) {
            opening.cancel()
            repo.notice(it)
          }
        }
      }
      position.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        private var dragging = false

        override fun onStartTrackingTouch(bar: SeekBar) {
          dragging = true
        }

        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
          if (fromUser && !dragging && null != viewModel.novel.value) {
            jump(viewModel.fromPercent(value))
          }
        }

        override fun onStopTrackingTouch(bar: SeekBar) {
          dragging = false
          if (null != viewModel.novel.value) {
            jump(viewModel.fromPercent(bar.progress))
          }
        }
      })
      listOf(back, more, previous, next, importPaper, dimmer, brighter).forEach {
        TooltipCompat.setTooltipText(it, it.contentDescription)
      }
      bookmark.setClickAction { toggleBookmark() }
      more.setClickAction { overflow() }
      previous.setClickAction { chapter(-1) }
      next.setClickAction { chapter(1) }
      importPaper.setClickAction { texture.launch(arrayOf("image/*")) }
    }
    if (null == savedInstanceState && returnToCover) {
      prepareOpening()
    }
    viewModel.open(repo, id)
    observeReader()
  }

  private fun prepareOpening() {
    val shelf = BookFrames.take(intent) as? BookFrames.Shelf ?: return
    opening.play(shelf, ::bars) { overlay ->
      if (shelf.width != overlay.width || shelf.height != overlay.height) {
        opening.cancel()
        return@play false
      }
      // Wait for the same layout used for the first live frame, including the saved source offset.
      if (!binding.reader.pageReady) {
        return@play false
      }
      val color = paperColor ?: return@play false
      val page = BookFrames.page(binding, color)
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
    // An interrupted opening closes in this window. Returning a page would play a second close.
    if (opening.reverseOpening(::finishWithoutTransition)) {
      return
    }
    val style = repo.readingStyle(options)
    if (!viewModel.failed.value && BookOpening.canAnimate(this, style)) {
      BookFrames.page(binding, style.paper)?.let { page ->
        val result = Intent().putExtra("book", id)
        BookFrames.put(result, page)
        setResult(RESULT_OK, result)
      }
    }
    finishWithoutTransition()
  }

  @Suppress("DEPRECATION")
  private fun finishWithoutTransition() {
    if (isFinishing || isDestroyed) {
      return
    }
    if (Build.VERSION_CODES.UPSIDE_DOWN_CAKE <= Build.VERSION.SDK_INT) {
      overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
    }
    finish()
    if (Build.VERSION_CODES.UPSIDE_DOWN_CAKE > Build.VERSION.SDK_INT) {
      overridePendingTransition(0, 0)
    }
  }

  private fun observeReader() {
    visible {
      launch {
        viewModel.failed.first { it }
        if (!opening.returning) {
          finish()
        }
      }
      launch {
        repo.options.collect { prefs ->
          val style = repo.readingStyle(prefs)
          if (paperColor != style.paper) {
            paperColor = style.paper
            paintWindow(style.paper)
          }
          if (immersive != prefs.flag("immersive", true)) {
            immersive = prefs.flag("immersive", true)
            bars()
          }
          panels.render(prefs, style)
          applyLight()
          syncAuto()
        }
      }
      launch {
        viewModel.controls.collect { state ->
          backPanel.isEnabled = state.interceptBack
          if (state.interceptBack) {
            binding.reader.clearTextSelection()
          }
          if (ReadingPanel.MENU != state.panel) {
            popup?.dismiss()
          }
          syncAuto()
          bars()
          panels.show(state)
        }
      }
      launch {
        // Brightness and changes to the auto-turn interval must not paginate the book again.
        val pages = repo.options.map {
          PageConfig(repo.readingStyle(it), it.text("font"), it.text("texture"))
        }.distinctUntilChanged()
        val highlights = repo.db.marks(id).map { marks ->
          bookmarks = marks.filter { 0 == it.color }
          binding.reader.setBookmarks(bookmarks.map { Position(it.chapter, it.start) })
          marks.filter { 0 != it.color }.map { Highlight(it.chapter, it.start, it.end, it.color) }
        }.distinctUntilChanged()
        combine(viewModel.novel.filterNotNull(), pages, highlights) { novel, page, marks ->
          novel to page.copy(style = page.style.copy(highlights = marks))
        }.collect { (novel, page) ->
          val previous = boundConfig
          if (boundNovel !== novel || previous != page) {
            val modeOnly = boundNovel === novel && null != previous && previous.sameTypesetting(page)
            boundNovel = novel
            boundConfig = page
            if (modeOnly) {
              binding.reader.updateTurnMode(page.style.mode)
            } else {
              binding.reader.bind(lifecycleScope, novel, viewModel.position ?: Position(), page.style)
              binding.position.progress = viewModel.percent()
            }
          }
        }
      }
      launch {
        SpeechService.spoken.collect { point ->
          panels.speechChanged(null != point)
          if (null != point && id == point.first && resumed && null == controls.auto) {
            jump(point.second)
          }
        }
      }
      while (true) {
        delay(1.seconds)
        if (resumed) {
          tick()
        }
      }
    }
  }

  private fun overflow() {
    popup?.dismiss()
    popup = PopupMenu(this, binding.more).also { menu ->
      menu.inflate(R.menu.reading)
      if (null != binding.reader.visibleBookmark) {
        menu.menu.findItem(R.id.add_bookmark).setTitle(R.string.remove_bookmark)
      }
      menu.setOnDismissListener { popup = null }
      menu.setMenuClickAction {
        when (it.itemId) {
          R.id.full_search  -> browse(SearchActivity::class.java)
          R.id.add_bookmark -> toggleBookmark()
          else              -> return@setMenuClickAction false
        }
        true
      }
      menu.show()
    }
  }

  private fun readAt(point: Position) {
    viewModel.controls.value = ReadingControls()
    jump(point)
  }

  private fun syncAuto() {
    val state = controls
    binding.reader.setAutoReading(state.auto, options.setting("auto"), !resumed || state.paused)
    updateAwake()
  }

  private fun updateAwake() {
    val minutes = options.setting("awake")
    val active = 0 < minutes && SystemClock.elapsedRealtime() - lastInteraction < minutes * 60000L
    binding.reader.keepScreenOn = resumed && ((null != controls.auto && !controls.paused) || 0 > minutes || active)
  }

  private fun updateBattery() {
    val battery = getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    binding.reader.batteryPercent = battery?.takeIf { it in 0..100 } ?: -1
  }

  private fun tick() {
    val now = SystemClock.elapsedRealtime()
    updateAwake()
    if (now - lastSave >= 15000L) {
      save(now)
      updateBattery()
    }
    val rest = options.setting("rest")
    if (0 < rest && now - session >= rest * 60000L) {
      session = now
      viewModel.controls.value = controls.rest()
      repo.notice(getString(R.string.rest_message, rest))
    }
  }

  private fun save(now: Long) {
    viewModel.save(repo, id, (now - lastSave) / 1000L)
    lastSave = now
  }

  override fun onResume() {
    super.onResume()
    resumed = true
    val now = SystemClock.elapsedRealtime()
    lastSave = now
    lastInteraction = now
    session = now
    lightSetting = null
    applyLight()
    updateBattery()
    syncAuto()
    bars()
    SpeechService.spoken.value?.let { (book, point) ->
      if (book == id && null == controls.auto) {
        jump(point)
      }
    }
  }

  override fun onPause() {
    resumed = false
    binding.reader.clearTextSelection()
    syncAuto()
    save(SystemClock.elapsedRealtime())
    brightness(-1f)
    super.onPause()
  }

  override fun onDestroy() {
    opening.cancel()
    popup?.dismiss()
    panels.release()
    binding.reader.close()
    super.onDestroy()
  }

  @Suppress("DEPRECATION")
  private fun allowPaperBehindNavigation() {
    // ReaderActivity already selects contrasting icons on Android 8 and newer.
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
    WindowCompat.getInsetsController(window, binding.root).run {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (opening.active || controls.paused || !options.flag("immersive", true)) {
        show(WindowInsetsCompat.Type.systemBars())
      } else {
        hide(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  private fun applyLight() {
    val level = options.setting("brightness")
    if (resumed && level != lightSetting) {
      lightSetting = level
      brightness(if (0 > level) -1f else level / 100f)
    }
  }

  private fun brightness(amount: Float) {
    window.let { window ->
      window.attributes = window.attributes.apply { this.screenBrightness = amount }
    }
  }

  private fun browse(destination: Class<*>) {
    val target = Intent(this, destination).putExtra("book", id)
      .putExtra("fromReader", true).putExtra("chapter", viewModel.position?.chapter ?: 0)
    location.launch(target)
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val up = KeyEvent.KEYCODE_VOLUME_UP == event.keyCode
    if (resumed && (up || KeyEvent.KEYCODE_VOLUME_DOWN == event.keyCode)) {
      val automatic = null != controls.auto
      if (automatic || (!controls.paused && options.flag("volume", true))) {
        if (!opening.active && KeyEvent.ACTION_DOWN == event.action) {
          if (automatic) {
            panels.speed(up)
          } else {
            binding.reader.turn(!up)
          }
        }
        return true
      }
    }
    return super.dispatchKeyEvent(event)
  }

  private fun chapter(change: Int) {
    val source = viewModel.novel.value ?: return
    val target = source.chapterIndex.adjacent(viewModel.position?.chapter ?: 0, change) ?: return
    jump(Position(target))
  }

  private fun jump(position: Position) {
    // The new page is laid out asynchronously. A pause can save this anchor first.
    viewModel.finished = false
    val source = viewModel.novel.value
    if (null == source) {
      viewModel.position = position
      return
    }
    viewModel.locate(position, source)
    binding.reader.jump(viewModel.position ?: return)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    viewModel.position?.let {
      outState.putInt("chapter", it.chapter)
      outState.putInt("offset", it.offset)
    }
    super.onSaveInstanceState(outState)
  }

  private fun toggleBookmark() {
    val reader = binding.reader
    if (!reader.pageReady) {
      return
    }
    val position = reader.visibleBookmark
    if (null == position) {
      reader.excerpt()?.let { annotate(it, SelectionAction.BOOKMARK) }
      return
    }
    // Reflow can bring multiple bookmarks into view. Remove only the first one in reading order.
    val bookmark = bookmarks.firstOrNull { it.chapter == position.chapter && it.start == position.offset } ?: return
    lifecycleScope.launch {
      repo.db.deleteMark(bookmark.id)
      repo.notice(getString(R.string.bookmark_removed))
    }
  }

  private fun actOnSelection(action: SelectionAction) {
    val selection = binding.reader.textSelection ?: return
    binding.reader.clearTextSelection()
    when (action) {
      SelectionAction.COPY  -> copyText(selection.text)
      SelectionAction.SHARE -> shareText(selection.text)
      else                  -> annotate(selection, action)
    }
  }

  private fun copyText(text: String) {
    try {
      val clipboard = requireNotNull(getSystemService(ClipboardManager::class.java))
      clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
      if (Build.VERSION_CODES.TIRAMISU > Build.VERSION.SDK_INT) {
        repo.notice(getString(R.string.selection_copied))
      }
    } catch (x: Throwable) {
      if (x !is RuntimeException) {
        throw x
      }
      repo.notice(getString(R.string.selection_copy_failed))
    }
  }

  private fun shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
      this.type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
      startActivity(Intent.createChooser(send, getString(R.string.selection_share)))
    } catch (x: Throwable) {
      if (x !is ActivityNotFoundException && x !is SecurityException) {
        throw x
      }
      repo.notice(getString(R.string.selection_share_unavailable))
    }
  }

  private fun annotate(selection: Selection, action: SelectionAction) {
    if (selection.text.isBlank()) {
      return
    }
    lifecycleScope.launch {
      var color = 0
      var content = ""
      if (SelectionAction.BOOKMARK != action) {
        val index = choose(this@ReadingActivity, getString(R.string.annotation_color), resources.getStringArray(R.array.marker_names).toList(), colors = markerColors)
        color = markerColors.getOrNull(index) ?: return@launch
        if (SelectionAction.NOTE == action) {
          content = input(getString(R.string.notes), "", 6) ?: return@launch
        }
      }
      val start = selection.start
      repo.db.annotate(Mark(UUID.randomUUID().toString(), id, start.chapter, start.offset, selection.end, selection.text, content, color))
      repo.notice(if (0 == color) getString(R.string.bookmark_added) else getString(R.string.annotation_saved))
    }
  }

  private fun speech() {
    val point = viewModel.position ?: return
    if (null != SpeechService.spoken.value) {
      stopService(Intent(this, SpeechService::class.java))
    } else {
      if (33 <= Build.VERSION.SDK_INT) {
        notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
      }
      val intent = Intent(this, SpeechService::class.java)
        .putExtra("book", id).putExtra("chapter", point.chapter).putExtra("offset", point.offset)
      ContextCompat.startForegroundService(this, intent)
    }
    viewModel.controls.value = ReadingControls()
  }
}
