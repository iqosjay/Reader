package com.roy.android.reader.modules.notes

import com.roy.android.reader.R
import com.roy.android.reader.database.Mark
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.reading.openPosition
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input

class NotesActivity : RowsActivity<NotesViewModel>() {
  override val model = NotesViewModel::class.java
  override val heading = R.string.marks
  override val searchHint = R.string.find_notes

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
