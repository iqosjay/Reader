package com.roy.android.reader.modules.importing

import android.content.ClipDescription
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.data.MimeTypes

class BookPicker(owner: BaseActivity<*, *>) {
  var onSelected: ((List<Uri>, Uri?) -> Unit)? = null

  private val documents by owner.activityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
    if (list.isNotEmpty()) {
      onSelected?.invoke(list, null)
    }
  }

  private val tree by owner.activityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    uri?.let { onSelected?.invoke(emptyList(), it) }
  }

  fun files() = documents.launch(arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN, MimeTypes.EPUB, MimeTypes.BINARY))
  fun folder() = tree.launch(null)
}
