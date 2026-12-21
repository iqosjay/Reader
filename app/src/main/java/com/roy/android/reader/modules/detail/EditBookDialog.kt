package com.roy.android.reader.modules.detail

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.text.InputType
import android.util.AttributeSet
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.centerInputText
import com.roy.android.reader.database.Book
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import com.roy.android.reader.util.await
import com.google.android.material.R as MaterialR

internal class EditBookDialog private constructor(builder: Builder) {
  class Builder(val host: AppCompatActivity, val book: Book) {
    fun build() = EditBookDialog(this)
  }

  private val host = builder.host
  private val prompt = MaterialAlertDialogBuilder(host)
  private val views = EditBookView(prompt.context)
  val title get() = views.titleInput.text.toString().trim()
  val author get() = views.authorInput.text.toString().trim()

  init {
    val colors = host.repo.options.value.palette(host)
    views.run {
      listOf(titleBox, authorBox).forEach {
        it.boxStrokeColor = colors.actionControl
        it.hintTextColor = ColorStateList.valueOf(colors.actionText)
        it.setEndIconTintList(ColorStateList.valueOf(colors.actionIcon))
        if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
          it.setCursorColor(ColorStateList.valueOf(colors.actionControl))
        }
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
    .setView(views)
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

  private class EditBookView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : ScrollView(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val titleBox = box(R.id.title_box, R.string.book_title)
    val authorBox = box(R.id.author_box, R.string.author)
    val titleInput = titleBox.input(R.id.title_input, EditorInfo.IME_ACTION_NEXT)
    val authorInput = authorBox.input(R.id.author_input, EditorInfo.IME_ACTION_DONE)

    init {
      titleInput.nextFocusForwardId = R.id.author_input
      val fields = LinearLayout(context).apply {
        this.orientation = LinearLayout.VERTICAL
        this.setPaddingRelative(24.dpi, 8.dpi, 24.dpi, 8.dpi)
        this.addView(titleBox, MATCH_PARENT, WRAP_CONTENT)
        this.addView(authorBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
          this.topMargin = 16.dpi
        })
      }
      addView(fields, MATCH_PARENT, WRAP_CONTENT)
    }

    private fun box(viewId: Int, label: Int) = TextInputLayout(context, null, MaterialR.attr.textInputOutlinedDenseStyle).apply {
      this.id = viewId
      this.hint = context.getString(label)
      this.endIconMode = TextInputLayout.END_ICON_CLEAR_TEXT
    }

    private fun TextInputLayout.input(viewId: Int, action: Int): TextInputEditText {
      val field = TextInputEditText(this.context).apply {
        this.id = viewId
        this.minHeight = 48.dpi
        this.imeOptions = action or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        this.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        this.textSize = 16f
        this.setSingleLine(true)
        this.centerInputText()
      }
      addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
      return field
    }
  }
}
