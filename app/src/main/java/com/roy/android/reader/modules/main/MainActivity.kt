package com.roy.android.reader.modules.main

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.data.Task
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.groups.GroupsActivity
import com.roy.android.reader.modules.history.HistoryActivity
import com.roy.android.reader.modules.importing.BookPicker
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.importing.ImportRowKeys
import com.roy.android.reader.modules.library.BookListActivity
import com.roy.android.reader.modules.library.BookListAdapter
import com.roy.android.reader.modules.library.ListContentView
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.ShelfRowKeys
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.BookOpening
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.launch

class MainActivity : BookListActivity<MainPresenter>() {
  override fun createPresenter() = MainPresenter()
  override val heading = R.string.shelf
  override val home = true
  private val picker = BookPicker(this) { files, tree -> presenter.importBooks(files, tree) }
  private val opening = BookOpening(this) { panel.list }
  private lateinit var menu: FloatingMenu
  private lateinit var shelfDrag: ShelfDrag

  override fun onCreate() {
    super.onCreate()
    val content = MainContentView(context)
    menu = content.attachShelf(panel)
    setContentView(content)
  }

  private class MainContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    fun attachShelf(shelf: ListContentView): FloatingMenu {
      shelf.id = R.id.shelf
      addView(shelf, MATCH_PARENT, MATCH_PARENT)
      return FloatingMenu(this, shelf)
    }
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    panel.list.setPadding(0, 0, 0, 96.dpi)
    shelfDrag = ShelfDrag(
      panel.list, adapter as BookListAdapter,
      enabled = {
        Lifecycle.State.RESUMED == lifecycle.currentState && !isFinishing && presenter.canDrag
      },
      save = presenter::saveShelfOrder
    )
    panel.bar.onMenuItemClick = menuClick@{ item ->
      if (isFinishing || Lifecycle.State.RESUMED != lifecycle.currentState) {
        return@menuClick false
      }
      when (item.itemId) {
        R.id.settings -> presentActivity(SettingsActivity())
        R.id.about    -> presentActivity(AboutActivity())
        else          -> false
      }
    }
    menu.run {
      bind(viewLifecycleOwner, onBackPressedDispatcher)
      action(menuDevice) { presentActivity(ImportActivity()) }
      action(menuNetwork, presenter::networkWarning)
    }
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        presenter.observeRequests { id ->
          opening.cancel()
          presentActivity(ReadingActivity(id))
        }
      }
    }
  }

  override fun showTask(task: Task?) {
    super.showTask(task)
    menu.setBusy(null != task)
  }

  override fun onPalette(colors: Palette) {
    super.onPalette(colors)
    menu.menuFab.let {
      it.backgroundTintList = ColorStateList.valueOf(colors.action)
      it.supportImageTintList = ColorStateList.valueOf(colors.onAction)
    }
    for (icon in listOf(menu.iconDevice, menu.iconNetwork)) {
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

  override fun onViewDestroyed() {
    opening.cancel()
    shelfDrag.release()
    menu.release()
    super.onViewDestroyed()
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
