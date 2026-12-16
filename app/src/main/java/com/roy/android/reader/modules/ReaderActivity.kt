package com.roy.android.reader.modules

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.databinding.ViewDataBinding
import com.roy.android.reader.common.BaseActivity
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

abstract class ReaderActivity<VM : BaseViewModel, Binding : ViewDataBinding> : BaseActivity<VM, Binding>() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    repo.syncLanguage(this)
    visible {
      repo.options.map { it.palette(this@ReaderActivity) }
        .distinctUntilChanged { a, b -> a.primary == b.primary && a.accent == b.accent && a.dark == b.dark && a.eink == b.eink }
        .collect { colors ->
          paintWindow(windowSurface(colors))
          onPalette(colors)
        }
    }
  }

  protected open fun windowSurface(colors: Palette) = colors.brand

  protected open fun legacyNavigationColor(surface: Int, darkIcons: Boolean) = if (darkIcons) Color.BLACK else surface

  @Suppress("DEPRECATION")
  protected fun paintWindow(surface: Int) {
    binding.root.setBackgroundColor(surface)
    val darkIcons = Color.BLACK == Palette.onSwatch(surface)
    WindowCompat.getInsetsController(window, binding.root).let {
      if (Build.VERSION_CODES.M <= Build.VERSION.SDK_INT) {
        it.isAppearanceLightStatusBars = darkIcons
      }
      if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
        it.isAppearanceLightNavigationBars = darkIcons
      } else {
        // These devices can draw only white navigation icons.
        window.navigationBarColor = legacyNavigationColor(surface, darkIcons)
      }
    }
  }

  protected open fun onPalette(colors: Palette) {}
}

fun Actionbar.paint(colors: Palette) {
  animated = !colors.eink
  this.colors(colors.brand, colors.onBrand, colors.action, colors.onAction)
}
