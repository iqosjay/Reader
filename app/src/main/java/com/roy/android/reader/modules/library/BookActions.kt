package com.roy.android.reader.modules.library

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.R
import com.roy.android.reader.repo
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import com.roy.android.reader.widgets.ReaderWidget
import kotlinx.coroutines.launch

internal fun bookArgs(id: String, chapter: Int? = null) = Bundle().apply {
  this.putString("book", id)
  if (null != chapter) {
    this.putInt("chapter", chapter)
  }
}

suspend fun AppCompatActivity.changeGroup(ids: List<String>, name: String) {
  val value = input(getString(R.string.group_name), name) ?: return
  repo.db.group(ids, value)
}

suspend fun AppCompatActivity.archiveBooks(ids: List<String>, archived: Boolean) {
  repo.db.archive(ids, archived)
  repo.scope.launch { ReaderWidget.update(repo.app) }
}

suspend fun AppCompatActivity.deleteBooks(ids: List<String>): Boolean {
  if (!confirm(getString(R.string.delete_count, ids.size), getString(R.string.delete_confirm))) {
    return false
  }
  return repo.delete(ids)
}
