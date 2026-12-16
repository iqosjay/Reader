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
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : BookListActivity<MainViewModel, ActivityMainBinding>() {
  override val layout = R.layout.activity_main
  override val model = MainViewModel::class.java
  override val heading = R.string.shelf
  override val home = true
  override val panel get() = binding.shelf
  private val picker = BookPicker(this)
  private val opening = BookOpening(this) { panel.list }
  private lateinit var menu: FloatingMenu
  private lateinit var shelfDrag: ShelfDrag

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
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
      startActivity(Intent(this, destination))
      true
    }
    menu = FloatingMenu(binding, this, onBackPressedDispatcher).also {
      it.action(binding.menuDevice) { startActivity(Intent(this, ImportActivity::class.java)) }
      it.action(binding.menuNetwork) { repo.notice(getString(R.string.network_warning)) }
    }
    visible {
      repo.task.collect { task ->
        menu.setBusy(null != task)
      }
    }
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.RESUMED) {
        repo.pendingOpen.collect { id ->
          if (null != id && repo.pendingOpen.compareAndSet(id, null)) {
            opening.cancel()
            startActivity(Intent(this@MainActivity, ReadingActivity::class.java).putExtra("book", id))
          }
        }
      }
    }
    if (null == savedInstanceState) {
      handle(intent)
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
          startActivity(Intent(this, ImportActivity::class.java))
        }
      }
      "history" -> startActivity(Intent(this, HistoryActivity::class.java))
      "groups"  -> startActivity(Intent(this, GroupsActivity::class.java))
      "notes"   -> startActivity(Intent(this, NotesActivity::class.java))
      "stats"   -> startActivity(Intent(this, StatisticsActivity::class.java))
      "sort"    -> chooseSetting("sort")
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

  override fun onDestroy() {
    shelfDrag.release()
    menu.release()
    super.onDestroy()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    opening.cancel()
    menu.collapse()
    handle(intent)
  }

  @Suppress("DEPRECATION")
  private fun handle(intent: Intent) {
    val uris = linkedSetOf<Uri>()
    when (intent.action) {
      Intent.ACTION_VIEW          -> intent.data?.let { uris.add(it) }
      Intent.ACTION_SEND          -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.add(it) }
      Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
      else                        -> {
        val id = intent.getStringExtra("resume") ?: return
        lifecycleScope.launch {
          repo.ready.first { it }
          if (null != repo.db.find(id)) {
            repo.pendingOpen.value = id
          }
        }
        return
      }
    }
    intent.clipData?.let { clip ->
      repeat(clip.itemCount) { index -> clip.getItemAt(index).uri?.let { uris.add(it) } }
    }
    if (uris.isNotEmpty()) {
      lifecycleScope.launch {
        repo.ready.first { it }
        repo.importFiles(uris.toList(), openAfter = Intent.ACTION_VIEW == intent.action)
      }
    }
  }
}
