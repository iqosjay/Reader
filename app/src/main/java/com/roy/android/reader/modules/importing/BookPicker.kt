package com.roy.android.reader.modules.importing

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.repo

class BookPicker(owner: AppCompatActivity) {
  private val documents = owner.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
    if (list.isNotEmpty()) {
      owner.repo.importFiles(list)
    }
  }

  private val tree = owner.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    uri?.let { owner.repo.importFiles(emptyList(), it) }
  }

  fun files() = documents.launch(arrayOf("text/plain", "application/epub+zip", "application/octet-stream"))
  fun folder() = tree.launch(null)
}
