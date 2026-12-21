package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.tabs.TabLayoutMediator
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Mark
import com.roy.android.reader.databinding.ReadingCatalogPanelBinding
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.reading.ReadingViewModel
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.parser.Position
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class CatalogColors(val paper: Int = Color.WHITE, val ink: Int = Color.BLACK, val accent: Int = Color.BLACK) {
  val muted = ColorUtils.blendARGB(ink, paper, .42f)
}

class CatalogPanel(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val views = ReadingCatalogPanelBinding.inflate(LayoutInflater.from(context), this, true)
  private var drawer: CatalogDrawerLayout? = null
  private var palette = CatalogColors()
  private var activity: ReadingActivity? = null
  private var book = ""
  private var jump: ((Position) -> Unit)? = null
  private var cancel: (() -> Unit)? = null
  private var pages: CatalogPagerAdapter? = null
  private var tabs: TabLayoutMediator? = null
  private var observing: Job? = null
  private var editing: Job? = null
  private var opened = false
  private val listener = object : DrawerLayout.SimpleDrawerListener() {
    override fun onDrawerClosed(drawerView: View) {
      if (this@CatalogPanel === drawerView) {
        closedByUser()
      }
    }

    override fun onDrawerStateChanged(newState: Int) {
      // A drag can reverse an opening transition before DrawerLayout reports its first fully open state.
      val layout = drawer ?: return
      if (DrawerLayout.STATE_IDLE == newState && !layout.isDrawerVisible(this@CatalogPanel)) {
        closedByUser()
      }
    }
  }

  init {
    views.let {
      it.cancel.setClickAction { dismiss() }
      ViewCompat.setAccessibilityHeading(it.title, true)
    }
    colors(palette.paper, palette.ink, palette.accent)
  }

  fun bind(page: ReadingActivity, bookId: String, onJump: (Position) -> Unit, onCancel: () -> Unit) {
    release()
    drawer = (parent as CatalogDrawerLayout).also {
      it.setDrawerTitle(Gravity.START, resources.getString(R.string.contents))
      it.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, this)
      it.addDrawerListener(listener)
    }
    activity = page
    book = bookId
    jump = onJump
    cancel = onCancel
  }

  fun colors(paper: Int, ink: Int, accent: Int) {
    palette = CatalogColors(paper, ink, Palette.readable(accent, paper))
    setBackgroundColor(paper)
    views.let {
      it.cancel.setTextColor(palette.accent)
      it.title.setTextColor(ink)
      it.divider.setBackgroundColor(ink)
      it.tabs.let { bar ->
        bar.setTabTextColors(palette.muted, ink)
        bar.setSelectedTabIndicatorColor(ink)
      }
    }
    pages?.colors(palette)
  }

  fun show(chapter: Int, animated: Boolean) {
    val owner = activity ?: return
    val layout = drawer ?: return
    if (opened || owner.isFinishing || owner.isDestroyed) {
      return
    }
    opened = true
    val eink = owner.repo.options.value.flag("eink")
    val adapter = pages ?: createPages(!eink)
    views.pager.setCurrentItem(adapter.contentsIndex, false)
    layout.let {
      it.eink = eink
      it.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, this)
      it.openDrawer(this, animated && !eink)
    }
    observing = owner.viewLifecycleOwner.lifecycleScope.launch {
      owner.viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        try {
          observe(owner, adapter, chapter)
        } catch (x: Throwable) {
          if (x is CancellationException || x is Error) {
            throw x
          }
          adapter.showError()
          owner.repo.notice(owner.repo.errorText(x, R.string.load_failed))
        }
      }
    }
  }

  private fun createPages(animated: Boolean): CatalogPagerAdapter {
    val adapter = CatalogPagerAdapter(context, animated, ::select, ::edit)
    pages = adapter
    adapter.colors(palette)
    views.pager.let {
      it.offscreenPageLimit = adapter.itemCount - 1
      it.adapter = adapter
    }
    tabs = TabLayoutMediator(views.tabs, views.pager, false, animated) { tab, index ->
      tab.setText(adapter.label(index))
    }.also { it.attach() }
    return adapter
  }

  private suspend fun observe(owner: ReadingActivity, adapter: CatalogPagerAdapter, chapter: Int) {
    val repo = owner.repo
    val model = ViewModelProvider(owner)[ReadingViewModel::class.java]
    // Reuse the reader's parsed index, which can contain tens of thousands of chapters.
    val novel = model.novel.filterNotNull().first()
    val chapters = novel.chapters
    val index = novel.chapterIndex
    if (0 == adapter.chapters.rows.itemCount) {
      val rows = withContext(Dispatchers.Default) {
        index.starts.map { start -> CatalogRow(start, chapters[start].title) }
      }
      adapter.chapters.update(rows)
    }
    adapter.chapters.current(index.ordinal(chapter))
    views.title.text = repo.db.find(book)?.title ?: resources.getString(R.string.contents)
    repo.db.marks(book).collect { marks ->
      val (bookmarks, thoughts) = withContext(Dispatchers.Default) {
        marks.map { mark ->
          val title = chapters.getOrNull(mark.chapter)?.title ?: repo.strings.getString(R.string.chapter_number, mark.chapter + 1)
          CatalogRow(mark.chapter, title, mark)
        }.partition { 0 == it.mark?.color }
      }
      adapter.bookmarks.update(bookmarks)
      adapter.thoughts.update(thoughts)
    }
  }

  private fun select(position: Position) {
    if (opened) {
      jump?.invoke(position)
    }
  }

  private fun dismiss() {
    if (opened) {
      cancel?.invoke()
    }
  }

  internal fun canPage(y: Float, dx: Float): Boolean {
    val direction = if (0f < dx) -1 else 1
    return views.run {
      when {
        y >= root.top + pager.top -> pager.canScrollHorizontally(direction)
        y >= root.top + tabs.top  -> tabs.canScrollHorizontally(direction)
        else                      -> false
      }
    }
  }

  private fun closedByUser() {
    if (opened) {
      hide(false)
      cancel?.invoke()
    }
  }

  private fun edit(mark: Mark) {
    val owner = activity ?: return
    if (!opened || (editing?.isActive ?: false)) {
      return
    }
    editing = owner.viewLifecycleOwner.lifecycleScope.launch {
      try {
        owner.editMark(mark)
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        owner.repo.notice(owner.repo.errorText(x, R.string.operation_failed))
      }
    }
  }

  private suspend fun ReadingActivity.editMark(mark: Mark) {
    val actions = listOf(getString(R.string.edit_content), getString(R.string.change_highlight), getString(R.string.delete))
    when (host.choose(viewLifecycleOwner, mark.excerpt.take(48), actions)) {
      0 -> host.input(getString(R.string.edit), mark.note, 6)?.let { repo.db.annotate(mark.copy(note = it)) }
      1 -> {
        val options = host.resources.getStringArray(R.array.marker_names).toList()
        val index = host.choose(viewLifecycleOwner, getString(R.string.highlight_color), options, markerColors.indexOf(mark.color), markerColors)
        markerColors.getOrNull(index)?.let { repo.db.annotate(mark.copy(color = it)) }
      }
      2 -> if (host.confirm(getString(R.string.delete_annotation), mark.excerpt.take(80))) {
        repo.db.deleteMark(mark.id)
      }
    }
  }

  fun hide(animated: Boolean) {
    opened = false
    observing?.cancel()
    observing = null
    editing?.cancel()
    editing = null
    drawer?.let {
      if ((!animated || it.eink) && it.isDrawerVisible(this)) {
        it.closeDrawer(this, false)
      }
      // Locking closed also settles an open or partially dragged drawer and disables edge peeking.
      if (DrawerLayout.LOCK_MODE_LOCKED_CLOSED != it.getDrawerLockMode(this)) {
        it.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, this)
      }
    }
  }

  fun release() {
    drawer?.removeDrawerListener(listener)
    hide(false)
    drawer = null
    tabs?.detach()
    tabs = null
    views.pager.adapter = null
    pages?.release()
    pages = null
    activity = null
    jump = null
    cancel = null
    views.title.text = null
  }
}
