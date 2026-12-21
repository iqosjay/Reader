package com.roy.android.reader.modules.importing

import android.net.Uri
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.map

internal object ImportRowKeys {
  const val FILES = "files"
  const val FOLDER = "folder"
  const val WIFI = "wifi"
  const val ENCODING_HEADER = "#encoding"
  const val COPY_HEADER = "#copy"
}

class ImportPresenter : ListPresenter() {
  val encoding get() = repo.options.value.text(PreferenceKeys.ENCODING)
  val pattern get() = repo.options.value.text(PreferenceKeys.PATTERN)

  fun importBooks(files: List<Uri>, tree: Uri?) = repo.importFiles(files, tree)

  fun setEncoding(value: String) = repo.configure(PreferenceKeys.ENCODING, value)

  fun setPattern(value: String) = repo.configure(PreferenceKeys.PATTERN, value)

  override fun rows(repo: Repository, args: Bundle) = repo.options.map { options ->
    val context = repo.strings
    listOf(
      Row(ImportRowKeys.FILES, context.getString(R.string.files), context.getString(R.string.multiple_files), context.getString(R.string.icon_file)),
      Row(ImportRowKeys.FOLDER, context.getString(R.string.scan_folder), context.getString(R.string.scan_nested), context.getString(R.string.icon_folder)),
      Row(ImportRowKeys.WIFI, context.getString(R.string.wifi_title), context.getString(R.string.wifi_brief), context.getString(R.string.icon_wifi)),
      Row(ImportRowKeys.ENCODING_HEADER, context.getString(R.string.txt_options)),
      Row(
        PreferenceKeys.ENCODING, context.getString(R.string.encoding),
        options.text(PreferenceKeys.ENCODING).ifEmpty { context.getString(R.string.auto_detect) }
      ),
      Row(
        PreferenceKeys.PATTERN, context.getString(R.string.chapter_pattern),
        options.text(PreferenceKeys.PATTERN).ifEmpty { context.getString(R.string.auto_detect) }
      ),
      Row(ImportRowKeys.COPY_HEADER, context.getString(R.string.independent_copy))
    )
  }
}
