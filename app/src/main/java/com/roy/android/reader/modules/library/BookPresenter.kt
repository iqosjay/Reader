package com.roy.android.reader.modules.library

import com.roy.android.reader.widgets.ReaderWidget
import kotlinx.coroutines.launch

abstract class BookPresenter : ListPresenter() {
  suspend fun changeGroup(ids: List<String>, name: String) {
    repo.db.group(ids, name)
  }

  suspend fun archiveBooks(ids: List<String>, archived: Boolean) {
    repo.db.archive(ids, archived)
    val repository = repo
    repository.scope.launch { ReaderWidget.update(repository.app) }
  }

  fun deleteBooks(ids: List<String>) = repo.delete(ids)
}
