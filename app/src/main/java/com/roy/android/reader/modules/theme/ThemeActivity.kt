package com.roy.android.reader.modules.theme

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.paint
import com.roy.android.reader.databinding.ActivityThemeBinding
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ThemeActivity : BaseActivity<ThemeViewModel, ActivityThemeBinding>() {
  override val layoutId = R.layout.activity_theme
  override val modelClass = ThemeViewModel::class.java
  private val adapter = ThemePaletteAdapter { color ->
    val current = repo.options.value
    val next = current.withThemeColor(color)
    if (isResumed && !isFinishing && next != current) {
      repo.configure(next)
    }
  }
  private lateinit var grid: GridLayoutManager
  private var entries = emptyList<ThemePaletteEntry>()
  private var scrollToSelection = false

  override fun onPageCreated(savedInstanceState: Bundle?) {
    super.onPageCreated(savedInstanceState)
    binding.vm = viewModel
    scrollToSelection = null == savedInstanceState
    binding.bar.let {
      it.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
      it.inflateMenu(R.menu.theme)
      it.onMenuItemClick = { item ->
        when (item.itemId) {
          R.id.mode  -> viewLifecycleOwner.lifecycleScope.launch { host.chooseSetting("night", viewLifecycleOwner) }
          R.id.reset -> {
            scrollToSelection = true
            repo.configure(repo.options.value.withDefaultTheme())
            updateSelection(repo.options.value.palette(context))
          }
        }
        true
      }
    }
    adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    grid = GridLayoutManager(context, 4)
    grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
      override fun getSpanSize(position: Int) = if (adapter.isHeading(position)) grid.spanCount else 1
    }
    binding.themePalette.let {
      it.layoutManager = grid
      it.itemAnimator = null
    }
    viewLifecycleOwner.lifecycleScope.launch {
      repo.ready.first { it }
      entries = viewModel.entries(repo.strings)
      adapter.updateItems(entries)
      binding.themePalette.adapter = adapter
      updateSelection(repo.options.value.palette(context))
    }
  }

  private fun updateSelection(colors: Palette) {
    if (entries.isEmpty()) {
      return
    }
    val index = entries.indexOfFirst { colors.primary == it.color }
    viewModel.selectedLabel.value = entries.getOrNull(index)?.label ?: getString(R.string.reader_color_code, colors.primary and 0xffffff)
    adapter.updateSelection(index, colors.text)
    if (scrollToSelection) {
      scrollToSelection = false
      val heading = (index downTo 0).firstOrNull { adapter.isHeading(it) } ?: 0
      grid.scrollToPositionWithOffset(heading, 0)
    }
  }

  override fun onPalette(colors: Palette) {
    binding.let {
      it.bar.paint(colors)
      it.themePalette.let { list ->
        list.setBackgroundColor(colors.background)
        list.setEmptyColors(colors.text, colors.muted)
      }
    }
    updateSelection(colors)
  }

  override fun onPageDestroyed() {
    binding.themePalette.adapter = null
    super.onPageDestroyed()
  }
}
