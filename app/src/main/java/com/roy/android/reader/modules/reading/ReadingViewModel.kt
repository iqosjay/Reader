package com.roy.android.reader.modules.reading

import androidx.lifecycle.viewModelScope
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.common.util.MyLogger
import com.roy.android.reader.data.Repository
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.statistics.today
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.widgets.ReaderWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReadingViewModel : BaseViewModel() {
  val heading = MutableStateFlow("")
  val bookmarked = MutableStateFlow(false)
  val novel = MutableStateFlow<Novel?>(null)
  val failed = MutableStateFlow(false)
  var position: Position? = null
  val controls = MutableStateFlow(ReadingControls())
  var previousTheme: Options? = null
  var settingsPage = 0
  var finished = false
  private var loading = false
  private var characters = 0L
  private var prefix = LongArray(0)

  fun open(repo: Repository, id: String) {
    if (loading || failed.value || null != novel.value) {
      return
    }
    loading = true
    viewModelScope.launch {
      try {
        repo.ready.first { it }
        val book = repo.db.find(id) ?: throw UserMessage(repo.strings.getString(R.string.book_removed))
        val source = withContext(Dispatchers.IO) { repo.novel(id) }
        prefix = LongArray(source.chapters.size + 1)
        source.chapters.forEachIndexed { index, chapter -> prefix[index + 1] = prefix[index] + chapter.length }
        locate(position ?: Position(book.chapter, book.position), source)
        novel.value = source
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        MyLogger.error("ReadingViewModel", "Unable to open book", x)
        repo.notice(repo.errorText(x, R.string.open_failed))
        failed.value = true
      } finally {
        loading = false
      }
    }
  }

  fun locate(target: Position, source: Novel, count: Boolean = false) {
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
    heading.value = section.title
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

  fun fromPercent(value: Int): Position {
    val offset = value * prefix.last() / 100
    val chapter = prefix.indexOfLast { it <= offset }.coerceIn(0, prefix.lastIndex - 1)
    return Position(chapter, (offset - prefix[chapter]).toInt())
  }

  fun save(repo: Repository, id: String, seconds: Long) {
    val anchor = position ?: return
    if (null == novel.value) {
      return
    }
    val progress = percent()
    val delta = characters
    characters = 0
    val time = System.currentTimeMillis()
    repo.scope.launch {
      repo.db.progress(id, anchor.chapter, anchor.offset, progress, time)
      if (0 < seconds || 0 < delta) {
        repo.db.record(today(), seconds, delta)
      }
      ReaderWidget.update(repo.app)
    }
  }
}
