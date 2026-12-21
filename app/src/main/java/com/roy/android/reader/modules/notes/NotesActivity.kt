package com.roy.android.reader.modules.notes

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withSave
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.database.Mark
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.reading.openPosition
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.roy.android.reader.theme.R as ThemeR

class NotesActivity(bookId: String = "") : RowsActivity<NotesPresenter>(bookArgs(bookId)) {
  override fun createPresenter() = NotesPresenter()
  override val heading = R.string.marks
  override val searchHint = R.string.find_notes
  override val emptyState = EmptyState(R.string.empty_marks, R.drawable.ic_empty_marks, R.string.empty_marks_hint)

  private val notesAdapter by lazy { NotesAdapter(viewLifecycleOwner.lifecycleScope, ::select) }
  private val displayed = MutableStateFlow<List<Row>>(emptyList())
  private val deleteIcon by lazy { getString(R.string.icon_delete) }
  private val iconPaint by lazy {
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = ResourcesCompat.getFont(context, ThemeR.font.material_icons)
      this.textSize = 24.dpf
      this.textAlign = Paint.Align.CENTER
      this.color = Color.WHITE
    }
  }
  private val swipe = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
    override fun getSwipeDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
      return if (null == notesAdapter.markId(viewHolder)) { 0 } else { ItemTouchHelper.LEFT }
    }

    override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

    override fun onChildDraw(canvas: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder,
      dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean) {
      if (ItemTouchHelper.ACTION_STATE_SWIPE == actionState && 0f > dX) {
        viewHolder.itemView.let { row ->
          canvas.withSave {
            clipRect(row.right + dX, row.top.toFloat(), row.right.toFloat(), row.bottom.toFloat())
            drawColor(if (repo.options.value.flag(PreferenceKeys.E_INK)) { Color.BLACK } else { 0xffc62828.toInt() })
            val x = row.right - 32.dpf
            val y = (row.top + row.bottom - iconPaint.ascent() - iconPaint.descent()) / 2f
            drawText(deleteIcon, x, y, iconPaint)
          }
        }
      }
      super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
      val id = notesAdapter.markId(viewHolder)
      val mark = id?.let(presenter::mark)
      if (ItemTouchHelper.LEFT != direction || null == mark) {
        clearView(panel.list, viewHolder)
        return
      }
      val deletion = presenter.swipe(mark)
      viewLifecycleOwner.lifecycleScope.launch {
        if (!deletion.await() && id == notesAdapter.markId(viewHolder)) {
          clearView(panel.list, viewHolder)
        }
      }
    }
  })

  override fun createAdapter() = notesAdapter

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    swipe.attachToRecyclerView(panel.list)
    // Snackbar attaches to the shared window, so only the active page may display it.
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        presenter.observeUndo(::showUndo)
      }
    }
  }

  override fun onRows(rows: List<Row>) {
    displayed.value = rows
  }

  private suspend fun showUndo(action: DeletedMark) {
    // A fast undo must not conflate the database emissions and leave a translated row on screen.
    val key = MARK_ROW_PREFIX + action.mark.id
    displayed.first { rows -> rows.none { it.key == key } }
    val duration = action.remaining
    if (0 >= duration) {
      return
    }
    val label = getString(R.string.annotation_deleted)
    fun message(seconds: Int) = getString(R.string.annotation_deleted_countdown, label, seconds)
    val callback = object : Snackbar.Callback() {
      override fun onShown(sb: Snackbar) {
        presenter.shown(action)
      }
    }
    val bar = Snackbar.make(panel.list, message(action.secondsLeft.value), duration)
      .setAction(R.string.undo) { presenter.undo(action) }
      .addCallback(callback)
    try {
      bar.show()
      action.secondsLeft.drop(1).collect { seconds ->
        // Let TalkBack announce the initial message without interrupting it for every tick.
        bar.let {
          it.view.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
          it.setText(message(seconds))
        }
      }
    } finally {
      bar.removeCallback(callback).dismiss()
    }
  }

  override fun onViewDestroyed() {
    swipe.attachToRecyclerView(null)
    super.onViewDestroyed()
  }

  override suspend fun perform(row: Row, long: Boolean) {
    presenter.mark(row.key.removePrefix(MARK_ROW_PREFIX))?.let { editMark(it) }
  }

  private suspend fun editMark(mark: Mark) {
    val actions = listOf(getString(R.string.locate), getString(R.string.edit_content), getString(R.string.change_highlight), getString(R.string.delete))
    when (host.choose(viewLifecycleOwner, mark.excerpt.take(45), actions)) {
      0 -> openPosition(mark.book, mark.chapter, mark.start)
      1 -> host.input(getString(R.string.edit), mark.note, 6)?.let { presenter.annotate(mark.copy(note = it)) }
      2 -> {
        val color = host.choose(viewLifecycleOwner, getString(R.string.highlight_color), resources.getStringArray(R.array.marker_names).toList(), colors = markerColors)
        markerColors.getOrNull(color)?.let { presenter.annotate(mark.copy(color = it)) }
      }
      3 -> if (host.confirm(getString(R.string.delete_annotation), mark.excerpt.take(80))) {
        presenter.delete(mark)
      }
    }
  }
}
