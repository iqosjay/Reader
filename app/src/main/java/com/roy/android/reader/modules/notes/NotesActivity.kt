package com.roy.android.reader.modules.notes

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.roy.android.reader.R
import com.roy.android.reader.database.Mark
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.reading.openPosition
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.repo
import com.roy.android.reader.theme.R as ThemeR
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotesActivity : RowsActivity<NotesViewModel>() {
  override val model = NotesViewModel::class.java
  override val heading = R.string.marks
  override val searchHint = R.string.find_notes
  override val emptyState = EmptyState(R.string.empty_marks, R.drawable.ic_empty_marks, R.string.empty_marks_hint)

  private val notesAdapter by lazy { NotesAdapter(lifecycleScope, ::select) }
  private val displayed = MutableStateFlow<List<Row>>(emptyList())
  private val deleteIcon by lazy { getString(R.string.icon_delete) }
  private val iconPaint by lazy {
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = ResourcesCompat.getFont(this@NotesActivity, ThemeR.font.material_icons)
      this.textSize = 24 * resources.displayMetrics.density
      this.textAlign = Paint.Align.CENTER
      this.color = Color.WHITE
    }
  }
  private val swipe = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
    override fun getSwipeDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
      return if (null == notesAdapter.markId(viewHolder)) 0 else ItemTouchHelper.LEFT
    }

    override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

    override fun onChildDraw(canvas: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder,
      dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean) {
      if (ItemTouchHelper.ACTION_STATE_SWIPE == actionState && 0f > dX) {
        viewHolder.itemView.let { row ->
          canvas.save()
          canvas.clipRect(row.right + dX, row.top.toFloat(), row.right.toFloat(), row.bottom.toFloat())
          canvas.drawColor(if (repo.options.value.flag("eink")) Color.BLACK else 0xffc62828.toInt())
          val x = row.right - 32 * resources.displayMetrics.density
          val y = (row.top + row.bottom - iconPaint.ascent() - iconPaint.descent()) / 2f
          canvas.drawText(deleteIcon, x, y, iconPaint)
          canvas.restore()
        }
      }
      super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
      val id = notesAdapter.markId(viewHolder)
      val mark = id?.let { viewModel.notes[it] }
      if (ItemTouchHelper.LEFT != direction || null == mark) {
        clearView(panel.list, viewHolder)
        return
      }
      val deletion = viewModel.swipe(repo, mark)
      lifecycleScope.launch {
        if (!deletion.await() && id == notesAdapter.markId(viewHolder)) {
          clearView(panel.list, viewHolder)
        }
      }
    }
  })

  override fun createAdapter() = notesAdapter

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    swipe.attachToRecyclerView(panel.list)
    visible {
      viewModel.deleted.collectLatest { action ->
        if (null != action) {
          showUndo(action)
        }
      }
    }
  }

  override fun onRows(rows: List<Row>) {
    displayed.value = rows
  }

  private suspend fun showUndo(action: DeletedMark) {
    // A fast undo must not conflate the database emissions and leave a translated row on screen.
    val key = "mark:${action.mark.id}"
    displayed.first { rows -> rows.none { it.key == key } }
    val duration = action.remaining
    if (0 >= duration) {
      return
    }
    val label = getString(R.string.annotation_deleted)
    fun message(seconds: Int) = getString(R.string.annotation_deleted_countdown, label, seconds)
    val callback = object : Snackbar.Callback() {
      override fun onShown(sb: Snackbar) {
        viewModel.shown(action)
      }
    }
    val bar = Snackbar.make(panel.list, message(action.secondsLeft.value), duration)
      .setAction(R.string.undo) { viewModel.undo(repo, action) }
      .addCallback(callback)
    try {
      bar.show()
      action.secondsLeft.drop(1).collect { seconds ->
        // Let TalkBack announce the initial message without interrupting it for every tick.
        bar.view.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        bar.setText(message(seconds))
      }
    } finally {
      bar.removeCallback(callback).dismiss()
    }
  }

  override fun onDestroy() {
    swipe.attachToRecyclerView(null)
    super.onDestroy()
  }

  override suspend fun perform(row: Row, long: Boolean) {
    viewModel.notes[row.key.substringAfter(':')]?.let { editMark(it) }
  }

  private suspend fun editMark(mark: Mark) {
    when (choose(this, mark.excerpt.take(45), listOf(getString(R.string.locate), getString(R.string.edit_content), getString(R.string.change_highlight), getString(R.string.delete)))) {
      0 -> openPosition(mark.book, mark.chapter, mark.start)
      1 -> input(getString(R.string.edit), mark.note, 6)?.let { repo.db.annotate(mark.copy(note = it)) }
      2 -> {
        val color = choose(this, getString(R.string.highlight_color), resources.getStringArray(R.array.marker_names).toList(), colors = markerColors)
        markerColors.getOrNull(color)?.let { repo.db.annotate(mark.copy(color = it)) }
      }
      3 -> if (confirm(getString(R.string.delete_annotation), mark.excerpt.take(80))) {
        repo.db.deleteMark(mark.id)
      }
    }
  }
}
