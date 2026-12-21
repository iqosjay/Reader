package com.roy.android.reader.modules.main

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.roy.android.reader.R
import com.roy.android.reader.databinding.ActivityMainBinding
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.groups.GroupsActivity
import com.roy.android.reader.modules.history.HistoryActivity
import com.roy.android.reader.modules.importing.BookPicker
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.BookListActivity
import com.roy.android.reader.modules.library.BookListAdapter
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

class MainActivity : BookListActivity<MainViewModel, ActivityMainBinding>() {
  override val layoutId = R.layout.activity_main
  override val modelClass = MainViewModel::class.java
  override val heading = R.string.shelf
  override val home = true
  override val panel get() = binding.shelf
  private val picker = BookPicker(this)
  private val opening = BookOpening(this) { panel.list }
  private lateinit var menu: FloatingMenu
  private lateinit var shelfDrag: ShelfDrag

  override fun onPageCreated(savedInstanceState: Bundle?) {
    super.onPageCreated(savedInstanceState)
    binding.vm = viewModel
    panel.list.setPadding(0, 0, 0, (96 * resources.displayMetrics.density).toInt())
    shelfDrag = ShelfDrag(
      panel.list, adapter as BookListAdapter,
      enabled = {
        Lifecycle.State.RESUMED == lifecycle.currentState && !isFinishing &&
          viewModel.query.value.isBlank() && viewModel.selection.value.isEmpty()
      },
      save = { ids -> viewModel.saveShelfOrder(repo, ids) }
    )
    panel.bar.onMenuItemClick = menuClick@{ item ->
      if (isFinishing || Lifecycle.State.RESUMED != lifecycle.currentState) {
        return@menuClick false
      }
      val destination = when (item.itemId) {
        R.id.settings -> SettingsActivity::class.java
        R.id.about    -> AboutActivity::class.java
        else          -> return@menuClick false
      }
      push(destination)
    }
    menu = FloatingMenu(binding, viewLifecycleOwner, onBackPressedDispatcher).also {
      it.action(binding.menuDevice) { push(ImportActivity::class.java) }
      it.action(binding.menuNetwork) { repo.notice(getString(R.string.network_warning)) }
    }
    visible {
      repo.task.collect { task ->
        menu.setBusy(null != task)
      }
    }
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        // The container must finish restoring every page before the first external navigation.
        yield()
        repo.pendingOpen.collect { id ->
          if (null != id) {
            opening.cancel()
            if (push(ReadingActivity::class.java, bookArgs(id))) {
              repo.pendingOpen.compareAndSet(id, null)
            }
          }
        }
      }
    }
  }

  override fun onPalette(colors: Palette) {
    super.onPalette(colors)
    binding.menuFab.let {
      it.backgroundTintList = ColorStateList.valueOf(colors.action)
      it.supportImageTintList = ColorStateList.valueOf(colors.onAction)
    }
    for (icon in listOf(binding.iconDevice, binding.iconNetwork)) {
      val fill = GradientDrawable().apply {
        this.shape = GradientDrawable.OVAL
        setColor(colors.action)
      }
      icon.let {
        it.background = RippleDrawable(getColorStateList(R.color.fab_ripple), fill, null)
        it.imageTintList = ColorStateList.valueOf(colors.onAction)
      }
    }
  }

  override suspend fun onShelfAction(row: Row) {
    when (row.key) {
      "hero"    -> {
        val book = row.book
        if (null != book) {
          opening.open(book.id)
        } else {
          push(ImportActivity::class.java)
        }
      }
      "history" -> push(HistoryActivity::class.java)
      "groups"  -> push(GroupsActivity::class.java)
      "notes"   -> push(NotesActivity::class.java)
      "stats"   -> push(StatisticsActivity::class.java)
      "sort"    -> host.chooseSetting("sort", viewLifecycleOwner)
      "files"   -> picker.files()
      "folder"  -> picker.folder()
    }
  }

  override fun onRows(rows: List<Row>) {
    shelfDrag.rowsChanged()
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (MotionEvent.ACTION_CANCEL == event.actionMasked) {
      shelfDrag.cancel()
    }
    return super.dispatchTouchEvent(event)
  }

  override fun onPause() {
    shelfDrag.cancel()
    super.onPause()
  }

  override fun onPageDestroyed() {
    opening.cancel()
    shelfDrag.release()
    menu.release()
    super.onPageDestroyed()
  }

  override fun onPageResult(result: Any) {
    opening.onPageResult(result)
  }

  @Suppress("DEPRECATION")
  internal fun onNewIntent(intent: Intent) {
    opening.cancel()
    menu.collapse()
    val uris = linkedSetOf<Uri>()
    when (intent.action) {
      Intent.ACTION_VIEW          -> intent.data?.let { uris.add(it) }
      Intent.ACTION_SEND          -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.add(it) }
      Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
      else                        -> {
        val id = intent.getStringExtra("resume") ?: return
        viewModel.resumeBook(repo, id)
        return
      }
    }
    intent.clipData?.let { clip ->
      repeat(clip.itemCount) { index -> clip.getItemAt(index).uri?.let { uris.add(it) } }
    }
    if (uris.isNotEmpty()) {
      repo.importFiles(uris.toList(), openAfter = Intent.ACTION_VIEW == intent.action)
    }
  }
}
