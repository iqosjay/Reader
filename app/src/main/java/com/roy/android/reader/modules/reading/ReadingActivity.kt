package com.roy.android.reader.modules.reading

import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.widget.SeekBar
import androidx.activity.OnBackPressedCallback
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class PageConfig(val style: ReadingStyle, val fontRevision: String, val textureRevision: String)

class ReadingActivity : ReaderActivity<ReadingViewModel, ActivityReadingBinding>() {
  override val layout = R.layout.activity_reading
  override val model = ReadingViewModel::class.java

  private val id by lazy { intent.getStringExtra("book").orEmpty() }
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
  private var temporaryLight = -1f
  private var lightSetting: Int? = null
  private var paperColor: Int? = null
  private var immersive: Boolean? = null

  override fun windowSurface(colors: Palette) = repo.readingStyle(options).paper

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val state = savedInstanceState ?: intent.extras
    if (null == viewModel.position && null != state && state.containsKey("chapter")) {
      viewModel.position = Position(state.getInt("chapter"), state.getInt("offset"))
    }
    // Keep the same text area while the system bars slide in and out over the paper.
    ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
      val edges = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
      view.setPadding(edges.left, edges.top, edges.right, maxOf(edges.bottom, keyboard.bottom))
      insets
    }
    panels = ReadingPanels(this, binding, viewModel, ::speech)
    onBackPressedDispatcher.addCallback(this, backPanel)
    binding.run {
      vm = viewModel
      catalogPanel.bind(this@ReadingActivity, id, ::readAt) { viewModel.controls.value = ReadingControls() }
      reader.let { view ->
        view.percentAt = viewModel::percentAt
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
        view.onLight = ::changeLight
        view.onSelection = { annotate(it) }
        view.onError = { repo.notice(it) }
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
      listOf(back, bookmark, more, previous, next, importPaper, dimmer, brighter).forEach {
        TooltipCompat.setTooltipText(it, it.contentDescription)
      }
      bookmark.setOnClickListener { reader.excerpt()?.let { annotate(it, true) } }
      more.setOnClickListener { overflow() }
      previous.setOnClickListener { chapter(-1) }
      next.setOnClickListener { chapter(1) }
      importPaper.setOnClickListener { texture.launch(arrayOf("image/*")) }
    }
    viewModel.open(repo, id)
    observeReader()
  }

  private fun observeReader() {
    visible {
      launch {
        viewModel.failed.first { it }
        finish()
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
          marks.filter { 0 != it.color }.map { Highlight(it.chapter, it.start, it.end, it.color) }
        }.distinctUntilChanged()
        combine(viewModel.novel.filterNotNull(), pages, highlights) { novel, page, marks ->
          novel to page.copy(style = page.style.copy(highlights = marks))
        }.collect { (novel, page) ->
          if (boundNovel !== novel || boundConfig != page) {
            boundNovel = novel
            boundConfig = page
            binding.reader.bind(lifecycleScope, novel, viewModel.position ?: Position(), page.style)
            binding.position.progress = viewModel.percent()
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
        delay(1000)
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
      menu.setOnDismissListener { popup = null }
      menu.setOnMenuItemClickListener {
        when (it.itemId) {
          R.id.full_search  -> browse(SearchActivity::class.java)
          R.id.add_bookmark -> binding.reader.excerpt()?.let { selection -> annotate(selection, true) }
          else              -> return@setOnMenuItemClickListener false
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
    syncAuto()
    save(SystemClock.elapsedRealtime())
    brightness(-1f)
    super.onPause()
  }

  override fun onDestroy() {
    popup?.dismiss()
    panels.release()
    binding.reader.close()
    super.onDestroy()
  }

  private fun bars() {
    if (!resumed) {
      return
    }
    WindowCompat.getInsetsController(window, binding.root).run {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (controls.paused || !options.flag("immersive", true)) {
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
      temporaryLight = if (0 > level) -1f else level / 100f
      brightness(temporaryLight)
    }
  }

  private fun changeLight(delta: Float) {
    temporaryLight = ((if (0 > temporaryLight) .5f else temporaryLight) + delta).coerceIn(.04f, 1f)
    brightness(temporaryLight)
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
        if (KeyEvent.ACTION_DOWN == event.action) {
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
    val target = (viewModel.position?.chapter ?: 0) + change
    val source = viewModel.novel.value ?: return
    if (target in source.chapters.indices) {
      jump(Position(target))
    }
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

  private fun annotate(selection: Selection, bookmark: Boolean = false) {
    if (selection.text.isBlank()) {
      return
    }
    lifecycleScope.launch {
      var color = 0
      var content = ""
      if (!bookmark) {
        val action = choose(this@ReadingActivity, selection.text.take(48), listOf(getString(R.string.highlight), getString(R.string.write_note), getString(R.string.add_bookmark)))
        if (0 > action) {
          return@launch
        }
        if (2 > action) {
          val index = choose(this@ReadingActivity, getString(R.string.annotation_color), resources.getStringArray(R.array.marker_names).toList(), colors = markerColors)
          color = markerColors.getOrNull(index) ?: return@launch
          if (1 == action) {
            content = input(getString(R.string.notes), "", 6) ?: return@launch
          }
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
