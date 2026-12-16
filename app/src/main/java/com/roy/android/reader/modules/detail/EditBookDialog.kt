package com.roy.android.reader.modules.detail

import android.content.res.ColorStateList
import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.roy.android.reader.R
import com.roy.android.reader.database.Book
import com.roy.android.reader.databinding.DialogEditBookBinding
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import com.roy.android.reader.util.await

internal class EditBookDialog private constructor(builder: Builder) {
  class Builder(val host: AppCompatActivity, val book: Book) {
    fun build() = EditBookDialog(this)
  }

  private val host = builder.host
  private val prompt = MaterialAlertDialogBuilder(host)
  private val views = DialogEditBookBinding.inflate(LayoutInflater.from(prompt.context))
  val title get() = views.titleInput.text.toString().trim()
  val author get() = views.authorInput.text.toString().trim()

  init {
    val colors = host.repo.options.value.palette(host)
    views.run {
      listOf(titleBox, authorBox).forEach {
        it.boxStrokeColor = colors.action
        it.hintTextColor = ColorStateList.valueOf(colors.action)
        it.isHintAnimationEnabled = !colors.eink
      }
      titleInput.run {
        setText(builder.book.title)
        setSelection(length())
        doAfterTextChanged {
          if (!it.isNullOrBlank()) {
            titleBox.error = null
          }
        }
      }
      authorInput.run {
        setText(builder.book.author)
        setSelection(length())
      }
    }
  }

  suspend fun await(): Int = prompt.setTitle(R.string.edit_book)
    .setView(views.root)
    .setPositiveButton(R.string.ok, null)
    .setNegativeButton(R.string.cancel, null)
    .await(host) {
      if (title.isNotEmpty()) {
        true
      } else {
        views.run {
          titleBox.error = host.getString(R.string.book_title_required)
          titleInput.requestFocus()
        }
        false
      }
    }
}
