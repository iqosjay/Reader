package com.roy.android.reader.modules.reading

import android.net.Uri
import android.os.SystemClock
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.common.util.MyLogger
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.database.Mark
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.reading.catalog.CatalogRow
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.readingStyle
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.settings.settings
import com.roy.android.reader.modules.settings.turnMode
import com.roy.android.reader.modules.speech.SpeechService
import com.roy.android.reader.modules.statistics.today
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.reader.AutoMode
import com.roy.android.reader.reader.Highlight
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.Selection
import com.roy.android.reader.widgets.ReaderWidget
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ReadingPresenter"

class ReadingPresenter(private val bookId: String) : BasePresenter<ReadingContract.IView>(), ReadingContract.ISettings {
  private val novel = MutableStateFlow<Novel?>(null)
  private var bookmarks = emptyList<Mark>()
  private var previousTheme: Options? = null
  private var loading = false
  private var finished = false
  private var characters = 0L
  private var prefix = LongArray(0)
  private var session = 0L
  private var lastSave = 0L
  private var resumed = false
  private var catalogChapter: Int? = null
  private var catalogJob: Job? = null
  private var catalogRows: List<CatalogRow>? = null

  val options get() = repo.options.value
  val style get() = repo.readingStyle(options)
  val ready get() = null != novel.value
  var settingsPage = 0
  var failed = false
    private set
  var position: Position? = null
    private set
  var controls = ReadingControls()
    private set(value) {
      if (field != value) {
        field = value
        iv?.showControls(value)
      }
    }

  override fun onAttach(iv: ReadingContract.IView) {
    if (failed) {
      iv.onOpenFailed()
      return
    }
    showCurrentHeading()
    observe {
      repo.options.collect { options -> this@ReadingPresenter.iv?.showOptions(options, repo.readingStyle(options)) }
    }
    iv.showControls(controls)
    observePages()
    observe {
      SpeechService.spoken.collect { point ->
        this@ReadingPresenter.iv?.showSpeech(null != point)
        followSpeech(point)
      }
    }
    observe {
      while (true) {
        delay(1.seconds)
        if (resumed) {
          tick()
        }
      }
    }
    if (null == catalogJob) {
      catalogChapter?.let { openCatalog(it) }
    }
  }

  override fun onDetach() {
    catalogJob = null
  }

  private fun observePages() {
    observe {
      // Brightness and the auto-turn interval don't affect pagination.
      val pages = repo.options.map {
        PageConfig(repo.readingStyle(it), it.text(PreferenceKeys.FONT), it.text(PreferenceKeys.TEXTURE))
      }.distinctUntilChanged()
      val highlights = repo.db.marks(bookId).map { marks ->
        bookmarks = marks.filter { 0 == it.color }
        iv?.showBookmarks(bookmarks.map { Position(it.chapter, it.start) })
        marks.filter { 0 != it.color }.map { Highlight(it.chapter, it.start, it.end, it.color) }
      }.distinctUntilChanged()
      combine(novel.filterNotNull(), pages, highlights) { source, page, marks ->
        source to page.copy(style = page.style.copy(highlights = marks))
      }.collect { (source, page) -> iv?.showPage(source, page) }
    }
  }

  fun open(initial: Position?) {
    if (loading || failed || ready) {
      return
    }
    position = position ?: initial
    loading = true
    scope.launch {
      try {
        repo.ready.first { it }
        val book = repo.db.find(bookId) ?: throw UserMessage(repo.strings.getString(R.string.book_removed))
        val source = withContext(Dispatchers.IO) { repo.novel(bookId) }
        prefix = LongArray(source.chapters.size + 1)
        source.chapters.forEachIndexed { index, chapter -> prefix[index + 1] = prefix[index] + chapter.length }
        locate(position ?: Position(book.chapter, book.position), source)
        novel.value = source
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        MyLogger.error(TAG, "Unable to open book", x)
        repo.notice(repo.errorText(x, R.string.open_failed))
        failed = true
        iv?.onOpenFailed()
      } finally {
        loading = false
      }
    }
  }

  private fun showCurrentHeading() {
    val current = position ?: return
    novel.value?.chapters?.getOrNull(current.chapter)?.let { iv?.showHeading(it.title) }
  }

  fun goToChapter(change: Int) {
    val source = novel.value ?: return
    val target = source.chapterIndex.adjacent(position?.chapter ?: 0, change) ?: return
    jump(Position(target))
  }

  fun goToPercent(value: Int) {
    if (ready) {
      jump(fromPercent(value))
    }
  }

  fun jump(target: Position) {
    // The new page is laid out asynchronously. A pause can save this anchor first.
    finished = false
    val source = novel.value
    if (null == source) {
      position = target
      return
    }
    locate(target, source)
    iv?.moveTo(position ?: return)
  }

  fun pageChanged(target: Position, atEnd: Boolean) {
    novel.value?.let { locate(target, it, true) }
    finished = atEnd
  }

  private fun locate(target: Position, source: Novel, count: Boolean = false) {
    val chapter = target.chapter.coerceIn(source.chapters.indices)
    val section = source.chapters[chapter]
    val offset = target.offset.coerceIn(0, maxOf(0, section.length - 1))
    val old = position
    if (count && null != old && old.chapter in source.chapters.indices) {
      val delta = prefix[chapter] + offset - prefix[old.chapter] - old.offset
      if (delta in 1L..8000L) {
        characters += delta
      }
    }
    position = Position(chapter, offset)
    iv?.showHeading(section.title)
  }

  fun percent() = precisePercent().toInt()

  fun precisePercent(): Float {
    if (finished) {
      return 100f
    }
    val anchor = position ?: return 0f
    return percentAt(anchor)
  }

  fun percentAt(anchor: Position): Float {
    if (anchor.chapter !in 0 until prefix.lastIndex || 0L == prefix.last()) {
      return 0f
    }
    return ((prefix[anchor.chapter] + anchor.offset) * 100.0 / prefix.last()).toFloat().coerceIn(0f, 100f)
  }

  private fun fromPercent(value: Int): Position {
    val offset = value * prefix.last() / 100
    val chapter = prefix.indexOfLast { it <= offset }.coerceIn(0, prefix.lastIndex - 1)
    return Position(chapter, (offset - prefix[chapter]).toInt())
  }

  fun resume() {
    resumed = true
    lastSave = SystemClock.elapsedRealtime()
    session = lastSave
    followSpeech(SpeechService.spoken.value)
  }

  private fun followSpeech(point: Pair<String, Position>?) {
    if (null != point && bookId == point.first && resumed && null == controls.auto) {
      jump(point.second)
    }
  }

  fun pause() {
    resumed = false
    save(SystemClock.elapsedRealtime())
  }

  private fun tick() {
    val now = SystemClock.elapsedRealtime()
    val refresh = 15000L <= now - lastSave
    if (refresh) {
      save(now)
    }
    iv?.onReadingTick(refresh)
    val rest = options.setting(PreferenceKeys.REST_ALERT)
    if (0 < rest && now - session >= rest * 60000L) {
      session = now
      controls = controls.rest()
      repo.notice(repo.strings.getString(R.string.rest_message, rest))
    }
  }

  private fun save(now: Long) {
    val seconds = (now - lastSave) / 1000L
    lastSave = now
    val anchor = position ?: return
    if (!ready) {
      return
    }
    val progress = percent()
    val delta = characters
    characters = 0
    val time = System.currentTimeMillis()
    val repository = repo
    val id = bookId
    repository.scope.launch {
      repository.db.progress(id, anchor.chapter, anchor.offset, progress, time)
      if (0 < seconds || 0 < delta) {
        repository.db.record(today(), seconds, delta)
      }
      ReaderWidget.update(repository.app)
    }
  }

  fun removeBookmark(position: Position) {
    // Reflow can bring multiple bookmarks into view. Remove just the first in reading order.
    val mark = bookmarks.firstOrNull { it.chapter == position.chapter && it.start == position.offset } ?: return
    scope.launch {
      repo.let { repository ->
        repository.db.deleteMark(mark.id)
        repository.notice(repository.strings.getString(R.string.bookmark_removed))
      }
    }
  }

  fun annotate(selection: Selection, note: String, color: Int) {
    val start = selection.start
    val mark = Mark(UUID.randomUUID().toString(), bookId, start.chapter, start.offset, selection.end, selection.text, note, color)
    scope.launch {
      repo.let { repository ->
        repository.db.annotate(mark)
        repository.notice(repository.strings.getString(if (0 == color) { R.string.bookmark_added } else { R.string.annotation_saved }))
      }
    }
  }

  fun openCatalog(chapter: Int) {
    catalogChapter = chapter
    if (null == iv) {
      return
    }
    catalogJob?.cancel()
    catalogJob = observe {
      try {
        val source = novel.filterNotNull().first()
        val index = source.chapterIndex
        val chapters = source.chapters
        // Reuse the parsed index, which can contain tens of thousands of chapters.
        val rows = catalogRows ?: withContext(Dispatchers.Default) {
          index.starts.map { start -> CatalogRow(start, chapters[start].title) }
        }.also { catalogRows = it }
        val title = repo.db.find(bookId)?.title ?: repo.strings.getString(R.string.contents)
        iv?.showCatalog(title, rows, index.ordinal(chapter))
        repo.db.marks(bookId).collect { marks ->
          val (bookmarks, thoughts) = withContext(Dispatchers.Default) {
            marks.map { mark ->
              val name = chapters.getOrNull(mark.chapter)?.title ?: repo.strings.getString(R.string.chapter_number, mark.chapter + 1)
              CatalogRow(mark.chapter, name, mark)
            }.partition { 0 == it.mark?.color }
          }
          iv?.showCatalogMarks(bookmarks, thoughts)
        }
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        iv?.showCatalogError()
        repo.notice(repo.errorText(x, R.string.load_failed))
      }
    }
  }

  fun closeCatalog() {
    catalogChapter = null
    catalogJob?.cancel()
    catalogJob = null
  }

  fun updateMark(mark: Mark, delete: Boolean = false) {
    scope.launch {
      try {
        if (delete) {
          repo.db.deleteMark(mark.id)
        } else {
          repo.db.annotate(mark)
        }
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        repo.notice(repo.errorText(x, R.string.operation_failed))
      }
    }
  }

  override fun resize(delta: Int) {
    val next = options.setting(PreferenceKeys.FONT_SIZE) + delta
    if (next in settings.getValue(PreferenceKeys.FONT_SIZE).values) {
      repo.configure(PreferenceKeys.FONT_SIZE, next)
    }
  }

  override fun chooseSpacing(leading: Int, paragraph: Int, letter: Int) {
    repo.configure(SpacingPreset(leading, paragraph, letter).applyTo(options))
  }

  override fun choosePaper(index: Int) {
    repo.configure(options.withPaper(index))
  }

  override fun chooseMode(mode: Mode) {
    if (mode != options.turnMode) {
      repo.configure(PreferenceKeys.TURN_MODE, mode.ordinal)
    }
  }

  fun tap() {
    controls = controls.tap()
  }

  fun back() {
    controls = controls.back()
  }

  fun dismissControls() {
    controls = ReadingControls()
  }

  fun openPanel(panel: ReadingPanel) {
    if (null != controls.auto) {
      return
    }
    if (ReadingPanel.THEME == panel) {
      previousTheme = options
    }
    controls = ReadingControls(panel)
  }

  fun startAuto(): Boolean {
    if (!ready) {
      return false
    }
    controls = ReadingControls(auto = options.autoMode())
    repo.notice(repo.strings.getString(R.string.reader_speed_tip))
    return true
  }

  fun stopAuto() {
    dismissControls()
    repo.notice(repo.strings.getString(R.string.auto_stopped))
  }

  fun switchMode(mode: AutoMode) {
    if (ReadingPanel.SPEED == controls.panel) {
      controls = controls.copy(auto = mode)
      repo.configure(PreferenceKeys.AUTO_MODE, mode.name)
    }
  }

  fun speed(faster: Boolean) {
    val seconds = (options.setting(PreferenceKeys.AUTO_INTERVAL) + if (faster) { -5 } else { 5 }).coerceIn(5, 120)
    if (seconds != options.setting(PreferenceKeys.AUTO_INTERVAL)) {
      repo.configure(PreferenceKeys.AUTO_INTERVAL, seconds)
    }
    if (!controls.paused) {
      repo.notice(repo.strings.getString(R.string.reader_speed_detail, seconds))
    }
  }

  fun importTexture(uri: Uri) {
    repo.asset(uri, PreferenceKeys.TEXTURE, previousTheme?.text(PreferenceKeys.TEXTURE).orEmpty())
  }

  fun canRestoreTheme(current: Options) = previousTheme?.let { current.restoreTheme(it) != current } ?: false

  fun restoreTheme() {
    previousTheme?.let { repo.restoreReadingTheme(options.restoreTheme(it)) }
  }

  internal fun chooseColor(kind: ReadingColor, value: Int) {
    val current = options.change(PreferenceKeys.READING_NIGHT, false)
    val next = when (kind) {
      ReadingColor.INK   -> current.change(PreferenceKeys.CUSTOM_INK, value)
      ReadingColor.PAPER -> {
        val preset = ReadingPaper.entries.firstOrNull { null == it.texture && value == it.color }
        val plain = current.change(PreferenceKeys.TEXTURE, "")
        if (null != preset) {
          plain.change(PreferenceKeys.PAPER, preset.ordinal).change(PreferenceKeys.CUSTOM_PAPER, "")
        } else {
          plain.change(PreferenceKeys.CUSTOM_PAPER, value)
        }
      }
    }
    repo.configure(next)
  }

  fun notice(text: String) = repo.notice(text)

  fun setBrightness(value: Int) = repo.configure(PreferenceKeys.BRIGHTNESS, value)

  fun setEyeCare(enabled: Boolean) = repo.configure(PreferenceKeys.EYE_CARE, enabled)

  fun toggleNight() = repo.configure(PreferenceKeys.READING_NIGHT, !options.flag(PreferenceKeys.READING_NIGHT))

  fun setSpacing(key: String, value: Int) {
    if (value != options.setting(key)) {
      repo.configure(key, value)
    }
  }

  fun resetSpacing(keys: List<String>) {
    repo.configure(options.copy(values = options.values - keys))
  }
}
