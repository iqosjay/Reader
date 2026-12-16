package com.roy.android.reader.modules.notes

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Mark
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.combine

class NotesViewModel : ListViewModel() {
  @Volatile var notes: Map<String, Mark> = emptyMap()
    private set

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.db.library(), repo.db.annotations(), this.query) { books, marks, text ->
      val context = repo.strings
      val id = args.getString("book").orEmpty()
      val query = text.trim()
      val catalog = books.associateBy { it.id }
      notes = marks.associateBy { it.id }
      marks.filter {
        (id.isEmpty() || id == it.book) && (it.excerpt.contains(query, true) || it.note.contains(query, true))
      }.map { mark ->
        val label = if (0 == mark.color) context.getString(R.string.bookmark) else if (mark.note.isBlank()) context.getString(R.string.highlight) else context.getString(R.string.notes)
        val name = catalog[mark.book]?.title.orEmpty()
        Row("mark:${mark.id}", mark.note.ifBlank { mark.excerpt }, context.getString(R.string.annotated_excerpt, label, name, mark.chapter + 1, mark.excerpt), context.getString(R.string.icon_bookmark), color = mark.color.takeIf { 0 != it })
      }
    }
}
