package com.roy.android.reader.util

import android.content.DialogInterface
import android.content.res.ColorStateList
import android.os.Build
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.centerInputText
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

const val ACCEPT = DialogInterface.BUTTON_POSITIVE
const val CANCEL = DialogInterface.BUTTON_NEGATIVE

internal suspend fun AlertDialog.Builder.await(
  host: AppCompatActivity,
  list: RecyclerListView? = null,
  entries: List<Row> = emptyList(),
  owner: LifecycleOwner? = null,
  validate: () -> Boolean = { true }
): Int {
  if (host.isFinishing || host.isDestroyed || !host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
    (null != owner && !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))) {
    return CANCEL
  }
  return suspendCancellableCoroutine { continuation ->
    val dialog = create()
    var result = CANCEL
    if (null != list && null != owner) {
      val adapter = RowAdapter(owner.lifecycleScope) { item, _ ->
        result = entries.indexOf(item)
        dialog.dismiss()
      }
      val palette = host.repo.options.value.palette(host)
      adapter.render(entries, palette)
      list.let {
        it.setEmptyColors(palette.text, palette.muted)
        it.adapter = adapter
        if (entries.isNotEmpty()) {
          it.scrollToPosition(entries.indexOfFirst { row -> row.selected }.coerceAtLeast(0))
        }
      }
    }
    dialog.let {
      it.setOnDismissListener {
        list?.adapter = null
        if (continuation.isActive) {
          continuation.resume(result)
        }
      }
      it.show()
      val palette = host.repo.options.value.palette(host)
      for (choice in listOf(CANCEL, ACCEPT)) {
        dialog.getButton(choice)?.let { button ->
          button.setTextColor(palette.actionText)
          button.setClickAction {
            if (ACCEPT == choice && !validate()) {
              return@setClickAction
            }
            result = choice
            dialog.dismiss()
          }
        }
      }
    }
    continuation.invokeOnCancellation { dialog.dismiss() }
  }
}

suspend fun AppCompatActivity.choose(owner: LifecycleOwner, title: String, items: List<String>, selected: Int = -1, colors: List<Int> = emptyList()): Int {
  val entries = items.mapIndexed { index, value ->
    Row(index.toString(), value, color = colors.getOrNull(index), selected = index == selected)
  }
  val list = RecyclerListView(this).apply { this.layoutManager = LinearLayoutManager(context) }
  return MaterialAlertDialogBuilder(this).setTitle(title).setView(list).setNegativeButton(getString(R.string.cancel), null).await(this, list, entries, owner)
}

suspend fun AppCompatActivity.input(title: String, before: String, lines: Int = 1): String? {
  val padding = 24.dpi
  val colors = repo.options.value.palette(this)
  val field = EditText(this).apply {
    this.textSize = 16f
    this.setSingleLine(1 == lines)
    this.maxLines = lines
    this.minHeight = 48.dpi
    this.backgroundTintList = ColorStateList(
      arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
      intArrayOf(colors.actionControl, colors.muted)
    )
    this.highlightColor = ColorUtils.setAlphaComponent(colors.actionControl, 64)
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      this.textCursorDrawable?.mutate()?.setTint(colors.actionControl)
    }
    this.centerInputText()
    this.setText(before)
    this.setSelection(before.length)
  }
  val container = FrameLayout(this).apply {
    this.setPadding(padding, 0, padding, 0)
    this.addView(field)
  }
  val answer = MaterialAlertDialogBuilder(this).setTitle(title).setView(container)
    .setPositiveButton(getString(R.string.ok), null).setNegativeButton(getString(R.string.cancel), null).await(this)
  return if (ACCEPT == answer) { field.text.toString().trim() } else { null }
}

suspend fun AppCompatActivity.confirm(title: String, detail: String): Boolean {
  val answer = MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail)
    .setPositiveButton(getString(R.string.ok), null).setNegativeButton(getString(R.string.cancel), null).await(this)
  return ACCEPT == answer
}
