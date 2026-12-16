package com.roy.android.reader.util

import android.content.DialogInterface
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

const val ACCEPT = DialogInterface.BUTTON_POSITIVE
const val CANCEL = DialogInterface.BUTTON_NEGATIVE

private suspend fun androidx.appcompat.app.AlertDialog.Builder.await(host: AppCompatActivity, list: RecyclerView? = null, entries: List<Row> = emptyList(), owner: LifecycleOwner? = null): Int {
  if (host.isFinishing || host.isDestroyed || !host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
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
      list.adapter = adapter
      adapter.render(entries, host.repo.options.value.palette(host))
      list.scrollToPosition(entries.indexOfFirst { it.selected }.coerceAtLeast(0))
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
      it.getButton(CANCEL)?.setTextColor(palette.ink)
      it.getButton(ACCEPT)?.setTextColor(palette.ink)
      it.getButton(ACCEPT)?.setOnClickListener {
        result = ACCEPT
        dialog.dismiss()
      }
    }
    continuation.invokeOnCancellation { dialog.dismiss() }
  }
}

suspend fun AppCompatActivity.choose(owner: LifecycleOwner, title: String, items: List<String>, selected: Int = -1, colors: List<Int> = emptyList()): Int {
  val entries = items.mapIndexed { index, value ->
    Row(index.toString(), value, color = colors.getOrNull(index), selected = index == selected)
  }
  val list = RecyclerView(this).apply { this.layoutManager = LinearLayoutManager(context) }
  return MaterialAlertDialogBuilder(this).setTitle(title).setView(list).setNegativeButton(getString(R.string.cancel), null).await(this, list, entries, owner)
}

suspend fun AppCompatActivity.input(title: String, before: String, lines: Int = 1): String? {
  val padding = (24 * resources.displayMetrics.density).toInt()
  val field = EditText(this).apply {
    this.textSize = 16f
    setSingleLine(1 == lines)
    this.maxLines = lines
    setText(before)
    setSelection(before.length)
  }
  val container = FrameLayout(this).apply {
    setPadding(padding, 0, padding, 0)
    addView(field)
  }
  val answer = MaterialAlertDialogBuilder(this).setTitle(title).setView(container)
    .setPositiveButton(getString(R.string.ok), null).setNegativeButton(getString(R.string.cancel), null).await(this)
  return if (ACCEPT == answer) field.text.toString().trim() else null
}

suspend fun AppCompatActivity.confirm(title: String, detail: String): Boolean {
  val answer = MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail)
    .setPositiveButton(getString(R.string.ok), null).setNegativeButton(getString(R.string.cancel), null).await(this)
  return ACCEPT == answer
}

suspend fun AppCompatActivity.info(title: String, detail: String) {
  MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail).setPositiveButton(getString(R.string.close), null).await(this)
}

suspend fun AppCompatActivity.chooseSingle(title: String, items: List<String>, selected: Int): Int {
  var result = CANCEL
  MaterialAlertDialogBuilder(this).setTitle(title)
    .setSingleChoiceItems(items.toTypedArray(), selected) { dialog, index ->
      result = index
      dialog.dismiss()
    }
    .setNegativeButton(R.string.cancel, null)
    .await(this)
  return result
}
