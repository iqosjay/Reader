package com.roy.android.reader.modules.importing

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.LifecycleOwner
import com.roy.android.reader.R
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowsActivity
import com.roy.android.reader.modules.settings.encodings
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.input

class ImportActivity : RowsActivity<ImportPresenter>() {
  override fun createPresenter() = ImportPresenter()
  override val heading = R.string.import_books
  private val picker = BookPicker(this).apply {
    this.onSelected = { files, tree -> presenter.importBooks(files, tree) }
  }

  override suspend fun perform(row: Row, long: Boolean) {
    when (row.key) {
      ImportRowKeys.FILES     -> picker.files()
      ImportRowKeys.FOLDER    -> picker.folder()
      ImportRowKeys.WIFI      -> presentActivity(TransferActivity())
      PreferenceKeys.ENCODING -> host.chooseEncoding(presenter.encoding, viewLifecycleOwner)?.let(presenter::setEncoding)
      PreferenceKeys.PATTERN  -> host.choosePattern(presenter.pattern)?.let(presenter::setPattern)
    }
  }
}

suspend fun AppCompatActivity.chooseEncoding(before: String, owner: LifecycleOwner): String? {
  val names = encodings.map { it.ifBlank { getString(R.string.auto_detect) } }
  return encodings.getOrNull(choose(owner, getString(R.string.encoding), names, encodings.indexOf(before)))
}

suspend fun AppCompatActivity.choosePattern(before: String): String? {
  val value = input(getString(R.string.pattern_input), before) ?: return null
  Regex(value)
  return value
}
