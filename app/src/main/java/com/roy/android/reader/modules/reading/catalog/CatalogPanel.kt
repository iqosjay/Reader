package com.roy.android.reader.modules.reading.catalog

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Mark
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.reading.ReadingPresenter
import com.roy.android.reader.modules.reading.readingRipple
import com.roy.android.reader.modules.reading.readingText
import com.roy.android.reader.modules.settings.markerColors
import com.roy.android.reader.parser.Position
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.util.choose
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class CatalogColors(val paper: Int = Color.WHITE, val ink: Int = Color.BLACK, val accent: Int = Color.BLACK) {
  val muted = ColorUtils.blendARGB(ink, paper, .42f)
}

class CatalogPanel(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val cancelButton = context.readingText(R.id.cancel, R.string.cancel, 14).also {
    it.readingRipple(borderless = true)
    it.minHeight = 48.dpi
    it.gravity = Gravity.CENTER
    it.setPaddingRelative(4.dpi, 0, 4.dpi, 0)
  }
  private val title = context.readingText(R.id.title, 0, 18).also {
    it.gravity = Gravity.CENTER
    it.ellipsize = TextUtils.TruncateAt.END
    it.maxLines = 1
    it.setTypeface(it.typeface, Typeface.BOLD)
  }
  private val tabBar = TabLayout(context).apply {
    this.id = R.id.tabs
    this.minimumHeight = 48.dpi
    this.tabGravity = TabLayout.GRAVITY_CENTER
    this.tabMode = TabLayout.MODE_AUTO
    this.setTabIndicatorFullWidth(false)
    this.setSelectedTabIndicator(GradientDrawable().also {
      it.setColor(Color.WHITE)
      it.setSize(-1, 2.dpi)
    })
    this.setBackgroundColor(Color.TRANSPARENT)
  }
  private val topBar = LinearLayout(context).apply {
    this.orientation = LinearLayout.VERTICAL
    this.elevation = 3.dpf
    this.outlineProvider = ViewOutlineProvider.BOUNDS
  }
  private val pager = ViewPager2(context).apply {
    this.id = R.id.pager
    this.isSaveEnabled = false
  }
  private val column = LinearLayout(context)
  private var presenter: ReadingPresenter? = null
  private var drawer: CatalogDrawerLayout? = null
  private var palette = CatalogColors()
  private var activity: ReadingActivity? = null
  var onJump: ((Position) -> Unit)? = null
  var onCancel: (() -> Unit)? = null
  private var pages: CatalogPagerAdapter? = null
  private var tabs: TabLayoutMediator? = null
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
    val header = FrameLayout(context).also { bar ->
      bar.minimumHeight = 64.dpi
      bar.addView(cancelButton, LayoutParams(80.dpi, WRAP_CONTENT, Gravity.CENTER_VERTICAL))
      bar.addView(title, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER).also {
        it.marginStart = 80.dpi
        it.marginEnd = 80.dpi
      })
    }
    topBar.run {
      addView(header, MATCH_PARENT, WRAP_CONTENT)
      addView(tabBar, MATCH_PARENT, WRAP_CONTENT)
    }
    column.let {
      it.orientation = LinearLayout.VERTICAL
      it.addView(topBar, MATCH_PARENT, WRAP_CONTENT)
      it.addView(pager, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    }
    addView(column)
    cancelButton.setClickAction { dismiss() }
    ViewCompat.setAccessibilityHeading(title, true)
    colors(palette.paper, palette.ink, palette.accent)
  }

  fun bind(page: ReadingActivity, presenter: ReadingPresenter) {
    release()
    drawer = (parent as CatalogDrawerLayout).also {
      it.setDrawerTitle(Gravity.START, resources.getString(R.string.contents))
      it.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, this)
      it.addDrawerListener(listener)
    }
    activity = page
    this.presenter = presenter
  }

  internal fun applyInsets(left: Int, top: Int, right: Int, bottom: Int) {
    setPadding(left, 0, right, bottom)
    topBar.setPadding(0, top, 0, 0)
  }

  fun colors(paper: Int, ink: Int, accent: Int) {
    palette = CatalogColors(paper, ink, Palette.readable(accent, paper))
    setBackgroundColor(paper)
    cancelButton.setTextColor(palette.accent)
    title.setTextColor(ink)
    topBar.setBackgroundColor(paper)
    tabBar.let { bar ->
      bar.setTabTextColors(palette.muted, ink)
      bar.setSelectedTabIndicatorColor(ink)
      for (index in 0 until bar.tabCount) {
        (bar.getTabAt(index)?.customView as? TextView)?.setTextColor(tabColors())
      }
    }
    pages?.colors(palette)
  }

  private fun tabColors() = ColorStateList(
    arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
    intArrayOf(palette.ink, palette.muted)
  )

  fun show(chapter: Int, animated: Boolean) {
    val owner = activity ?: return
    val layout = drawer ?: return
    if (opened || owner.isFinishing || owner.isDestroyed) {
      return
    }
    val source = presenter ?: return
    opened = true
    val eink = source.options.flag(PreferenceKeys.E_INK)
    val adapter = pages ?: createPages(!eink)
    pager.setCurrentItem(adapter.contentsIndex, false)
    layout.let {
      it.eink = eink
      it.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, this)
      it.openDrawer(this, animated && !eink)
    }
    source.openCatalog(chapter)
  }

  private fun createPages(animated: Boolean): CatalogPagerAdapter {
    val adapter = CatalogPagerAdapter(context).apply {
      this.animated = animated
      this.onJump = ::select
      this.onEdit = ::edit
    }
    pages = adapter
    adapter.colors(palette)
    pager.let {
      it.offscreenPageLimit = adapter.itemCount - 1
      it.adapter = adapter
    }
    tabs = TabLayoutMediator(tabBar, pager, false, animated) { tab, index ->
      val label = adapter.label(index)
      tab.setContentDescription(label)
      tab.setCustomView(context.readingText(NO_ID, label, 16).also {
        it.minWidth = 48.dpi
        it.gravity = Gravity.CENTER
        it.maxLines = 1
        it.setTextColor(tabColors())
      })
    }.also { it.attach() }
    return adapter
  }

  fun showChapters(bookTitle: String, chapters: List<CatalogRow>, current: Int) {
    val adapter = pages ?: return
    if (0 == adapter.chapters.rows.itemCount) {
      adapter.chapters.update(chapters)
    }
    adapter.chapters.current(current)
    title.text = bookTitle
  }

  fun showMarks(bookmarks: List<CatalogRow>, thoughts: List<CatalogRow>) {
    pages?.let {
      it.bookmarks.update(bookmarks)
      it.thoughts.update(thoughts)
    }
  }

  fun showError() {
    pages?.showError()
  }

  private fun select(position: Position) {
    if (opened) {
      onJump?.invoke(position)
    }
  }

  private fun dismiss() {
    if (opened) {
      onCancel?.invoke()
    }
  }

  internal fun canPage(y: Float, dx: Float): Boolean {
    val direction = if (0f < dx) { -1 } else { 1 }
    return when {
      y >= column.top + pager.top               -> pager.canScrollHorizontally(direction)
      y >= column.top + topBar.top + tabBar.top -> tabBar.canScrollHorizontally(direction)
      else                                      -> false
    }
  }

  private fun closedByUser() {
    if (opened) {
      hide(false)
      onCancel?.invoke()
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
      0 -> host.input(getString(R.string.edit), mark.note, 6)?.let { this@CatalogPanel.presenter?.updateMark(mark.copy(note = it)) }
      1 -> {
        val options = host.resources.getStringArray(R.array.marker_names).toList()
        val index = host.choose(viewLifecycleOwner, getString(R.string.highlight_color), options, markerColors.indexOf(mark.color), markerColors)
        markerColors.getOrNull(index)?.let { this@CatalogPanel.presenter?.updateMark(mark.copy(color = it)) }
      }
      2 -> if (host.confirm(getString(R.string.delete_annotation), mark.excerpt.take(80))) {
        this@CatalogPanel.presenter?.updateMark(mark, delete = true)
      }
    }
  }

  fun hide(animated: Boolean) {
    opened = false
    presenter?.closeCatalog()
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
    pager.adapter = null
    pages?.release()
    pages = null
    activity = null
    presenter = null
    onJump = null
    onCancel = null
    title.text = null
  }
}
