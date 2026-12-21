package com.roy.android.reader.modules.notes

import android.os.Bundle
import android.os.SystemClock
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Mark
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.parser.ChapterIndex
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal const val MARK_ROW_PREFIX = "mark:"

private const val UNDO_MILLIS = 5000
private const val SECOND_MILLIS = 1000

internal class DeletedMark(val mark: Mark, private val now: () -> Long = SystemClock::elapsedRealtime) {
  private var deadline = 0L
  val secondsLeft = MutableStateFlow(UNDO_MILLIS / SECOND_MILLIS)

  // Start when visible so a queued snackbar gets the full window, even after a rapid second swipe.
  val remaining: Int
    get() = if (0L == deadline) { UNDO_MILLIS } else { (deadline - now()).coerceAtLeast(0L).toInt() }

  fun startTimer(): Boolean {
    if (0L != deadline) {
      return false
    }
    deadline = now() + UNDO_MILLIS
    return true
  }

  // Recalculate from the original deadline so a late frame never extends the countdown.
  fun tick(): Int {
    val millis = remaining
    if (0 == millis) {
      return 0
    }
    val wholeSeconds = (millis - 1) / SECOND_MILLIS
    secondsLeft.value = wholeSeconds + 1
    return millis - wholeSeconds * SECOND_MILLIS
  }
}

class NotesPresenter : ListPresenter() {
  @Volatile private var notes: Map<String, Mark> = emptyMap()
  private val deleted = MutableStateFlow<DeletedMark?>(null)
  private var swipeNumber = 0L

  fun mark(id: String) = notes[id]

  suspend fun annotate(mark: Mark) = repo.db.annotate(mark)

  suspend fun delete(mark: Mark) = repo.db.deleteMark(mark.id)

  internal suspend fun observeUndo(show: suspend (DeletedMark) -> Unit) {
    deleted.collectLatest { action ->
      if (null != action) {
        show(action)
      }
    }
  }

  internal fun swipe(mark: Mark) = scope.async {
    val number = ++swipeNumber
    deleted.value = null
    val saved = write { repo.db.deleteMark(mark.id) }
    if (saved && number == swipeNumber) {
      deleted.value = DeletedMark(mark)
    }
    saved
  }

  internal fun shown(action: DeletedMark) {
    if (deleted.value !== action || !action.startTimer()) {
      return
    }
    scope.launch {
      while (deleted.value === action) {
        val wait = action.tick()
        if (0 == wait) {
          deleted.compareAndSet(action, null)
          break
        }
        delay(wait.milliseconds)
      }
    }
  }

  internal fun undo(action: DeletedMark) {
    if (0 < action.remaining && deleted.compareAndSet(action, null)) {
      scope.launch {
        write { repo.db.annotate(action.mark) }
      }
    }
  }

  private suspend fun write(block: suspend () -> Unit): Boolean {
    return try {
      block()
      true
    } catch (x: Throwable) {
      if (x is CancellationException || x is Error) {
        throw x
      }
      repo.notice(repo.errorText(x, R.string.operation_failed))
      false
    }
  }

  override fun rows(repo: Repository, args: Bundle): Flow<List<Row>> {
    // Reuse each book's mapping across all marks and searches while this list is open.
    val indices = mutableMapOf<String, ChapterIndex?>()
    return combine(repo.db.library(), repo.db.annotations(), this.query) { books, marks, text ->
      val context = repo.strings
      val id = args.getString(PageArgs.BOOK).orEmpty()
      val query = text.trim()
      val catalog = books.associateBy { it.id }
      notes = marks.associateBy { it.id }
      marks.filter {
        (id.isEmpty() || id == it.book) && (it.excerpt.contains(query, true) || it.note.contains(query, true))
      }.map { mark ->
        val label = if (0 == mark.color) {
          context.getString(R.string.bookmark)
        } else if (mark.note.isBlank()) {
          context.getString(R.string.highlight)
        } else {
          context.getString(R.string.notes)
        }
        val name = catalog[mark.book]?.title.orEmpty()
        val title = mark.note.ifBlank { mark.excerpt }.trim()
        if (mark.book !in indices) {
          currentCoroutineContext().ensureActive()
          indices[mark.book] = repo.splitChapters(mark.book)
        }
        val ordinal = indices[mark.book]?.ordinal(mark.chapter)?.takeIf { 0 <= it } ?: mark.chapter
        val detail = context.getString(R.string.annotated_excerpt, label, name, ordinal + 1, mark.excerpt)
        Row(MARK_ROW_PREFIX + mark.id, title, detail, context.getString(R.string.icon_bookmark), color = mark.color.takeIf { 0 != it })
      }
    }
  }
}
