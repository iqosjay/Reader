package com.roy.android.reader.modules.importing

import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.base.BaseActivity

class BookPicker(owner: BaseActivity<*, *>) {
  private val documents by owner.activityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
    if (list.isNotEmpty()) {
      owner.repo.importFiles(list)
    }
  }

  private val tree by owner.activityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    uri?.let { owner.repo.importFiles(emptyList(), it) }
  }

  fun files() = documents.launch(arrayOf("text/plain", "application/epub+zip", "application/octet-stream"))
  fun folder() = tree.launch(null)
}
