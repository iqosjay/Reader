package com.roy.android.reader.modules.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.roy.android.reader.R
import com.roy.android.reader.common.widgets.MenuDrawable
import com.roy.android.reader.data.Task
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.about.LicensesActivity
import com.roy.android.reader.modules.groups.GroupsActivity
import com.roy.android.reader.modules.history.HistoryActivity
import com.roy.android.reader.modules.importing.BookPicker
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.importing.ImportRowKeys
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.library.BookListActivity
import com.roy.android.reader.modules.library.BookListAdapter
import com.roy.android.reader.modules.library.ListContentView
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.ShelfRowKeys
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.launch

class MainActivity : BookListActivity<MainPresenter>() {
  override fun createPresenter() = MainPresenter()
  override val heading = R.string.shelf
  private val picker = BookPicker(this).apply {
    this.onSelected = { files, tree -> presenter.importBooks(files, tree) }
  }
  private val opening by lazy { BookOpening(this, panel.list) }
  private val drawer get() = (contentView as MainContentView).drawer
  internal val drawerOpen get() = drawer.isDrawerOpen(Gravity.START)
  private var busy = false
  private lateinit var menu: FloatingMenu
  private lateinit var shelfDrag: ShelfDrag

  override fun onCreate() {
    super.onCreate()
    actionbar.searchBackDescription = getString(R.string.back)
    val content = MainContentView(context)
    menu = content.attachShelf(panel)
    setContentView(content)
  }

  private class MainContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val drawer = ShelfDrawerLayout(context)

    fun attachShelf(shelf: ListContentView): FloatingMenu {
      addView(drawer, MATCH_PARENT, MATCH_PARENT)
      shelf.id = R.id.shelf
      drawer.content.addView(shelf, MATCH_PARENT, MATCH_PARENT)
      return FloatingMenu(drawer.content, shelf)
    }
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    // Let the modal drawer cover the system bars while the shelf remains inset.
    ViewCompat.setOnApplyWindowInsetsListener(contentView) { _, insets ->
      val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
      drawer.applyInsets(insets.getInsets(types))
      insets
    }
    shelfDrag = ShelfDrag(panel.list, adapter as BookListAdapter).apply {
      this.canReorder = {
        Lifecycle.State.RESUMED == lifecycle.currentState && !isFinishing && presenter.canDrag
      }
      this.onOrderChanged = presenter::saveShelfOrder
      this.onDragChanged = { drawer.lock(ShelfDrawerLayout.Lock.DRAG, it) }
    }
    drawer.let {
      it.onSelect = ::selectDrawerItem
      it.bind(viewLifecycleOwner, onBackPressedDispatcher)
    }
    onSelectionChanged(presenter.selectedIds.size)
    visible {
      presenter.drawerStats().collect { drawer.showStats(it) }
    }
    menu.run {
      onExpandedChanged = { drawer.lock(ShelfDrawerLayout.Lock.FAB, it) }
      bind(viewLifecycleOwner, onBackPressedDispatcher)
      onDevice = { presentActivity(ImportActivity()) }
      onNetwork = presenter::networkWarning
    }
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        presenter.observeRequests { id ->
          drawer.dismiss()
          menu.reset()
          opening.cancel()
          presentActivity(ReadingActivity(id))
        }
      }
    }
  }

  private fun selectDrawerItem(id: Int) {
    if (!isResumed || isFinishing) {
      return
    }
    when (id) {
      R.id.drawer_today    -> presentActivity(StatisticsActivity())
      R.id.drawer_books    -> {
        drawer.dismiss(animationsEnabled())
        (panel.list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0)
      }
      R.id.drawer_theme    -> presentActivity(ThemeActivity())
      R.id.drawer_reading  -> presentActivity(ReadingSettingsActivity())
      R.id.drawer_wifi     -> presentActivity(TransferActivity())
      R.id.drawer_archive  -> presentActivity(ArchiveActivity())
      R.id.drawer_settings -> presentActivity(SettingsActivity())
      R.id.drawer_about    -> presentActivity(AboutActivity())
      R.id.drawer_licenses -> presentActivity(LicensesActivity())
    }
  }

  override fun onSearchModeChanged(open: Boolean) {
    drawer.lock(ShelfDrawerLayout.Lock.SEARCH, open)
    menu.setAvailable(!open && !busy && presenter.selectedIds.isEmpty())
  }

  override fun onSelectionChanged(count: Int) {
    val selecting = 0 < count
    drawer.lock(ShelfDrawerLayout.Lock.SELECTION, selecting)
    menu.setAvailable(!selecting && !busy && !actionbar.searchOpen)
    if (selecting) {
      actionbar.navigation(MenuDrawable.Icon.BACK, getString(R.string.back)) {
        presenter.setSelection(emptySet())
      }
    } else {
      actionbar.navigation(MenuDrawable.Icon.MENU, getString(R.string.open_navigation_drawer)) {
        drawer.openMenu()
      }
    }
  }

  override fun showTask(task: Task?) {
    super.showTask(task)
    busy = null != task
    menu.setAvailable(!busy && !actionbar.searchOpen && presenter.selectedIds.isEmpty())
  }

  override fun onPalette(colors: Palette) {
    super.onPalette(colors)
    drawer.paint(colors)
    menu.paint(colors)
  }

  override suspend fun onShelfAction(row: Row) {
    when (row.key) {
      ShelfRowKeys.HERO       -> {
        val book = row.book
        if (null != book) {
          opening.open(book.id)
        } else {
          presentActivity(ImportActivity())
        }
      }
      ShelfRowKeys.HISTORY    -> presentActivity(HistoryActivity())
      ShelfRowKeys.GROUPS     -> presentActivity(GroupsActivity())
      ShelfRowKeys.NOTES      -> presentActivity(NotesActivity())
      ShelfRowKeys.STATISTICS -> presentActivity(StatisticsActivity())
      PreferenceKeys.SORT     -> host.chooseSetting(PreferenceKeys.SORT, viewLifecycleOwner)
      ImportRowKeys.FILES     -> picker.files()
      ImportRowKeys.FOLDER    -> picker.folder()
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

  override fun onStop() {
    // ActivityLayout hides the outgoing root once the incoming page covers it.
    // A normal trip to the background leaves this root visible and its drawer intact.
    if (View.INVISIBLE == contentView.visibility && drawerOpen) {
      drawer.dismiss()
    }
    super.onStop()
  }

  override fun onViewDestroyed() {
    opening.cancel()
    shelfDrag.release()
    menu.release()
    drawer.release()
    super.onViewDestroyed()
  }

  override fun onPageResult(result: Any) {
    opening.onPageResult(result)
  }

  @Suppress("DEPRECATION")
  internal fun onNewIntent(intent: Intent) {
    opening.cancel()
    drawer.dismiss()
    menu.reset()
    val uris = linkedSetOf<Uri>()
    when (intent.action) {
      Intent.ACTION_VIEW          -> intent.data?.let { uris.add(it) }
      Intent.ACTION_SEND          -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.add(it) }
      Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
      else                        -> {
        val id = intent.getStringExtra(LauncherActivity.EXTRA_RESUME) ?: return
        presenter.resumeBook(id)
        return
      }
    }
    intent.clipData?.let { clip ->
      repeat(clip.itemCount) { index -> clip.getItemAt(index).uri?.let { uris.add(it) } }
    }
    if (uris.isNotEmpty()) {
      presenter.importBooks(uris.toList(), openAfter = Intent.ACTION_VIEW == intent.action)
    }
  }
}
