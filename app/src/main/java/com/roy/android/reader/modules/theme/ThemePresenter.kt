package com.roy.android.reader.modules.theme

import android.view.View
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.theme.Palette

interface ThemeContract {
  interface IView : IBaseView {
    fun changeTheme(source: View, next: Options)
  }
}

class ThemePresenter : BasePresenter<ThemeContract.IView>() {
  val names = listOf(R.string.theme_violet, R.string.theme_ocean, R.string.theme_teal, R.string.theme_rose, R.string.theme_amber)
  internal val mode get() = repo.options.value.appearanceMode

  internal fun selectMode(source: View, next: AppearanceMode) {
    if (next != mode) {
      iv?.changeTheme(source, repo.options.value.change(PreferenceKeys.THEME_MODE, next.value))
    }
  }

  fun select(source: View, index: Int) {
    iv?.changeTheme(source, repo.options.value.withSeed(Palette.seeds[index]))
  }

  fun wallpaper(source: View, enabled: Boolean) {
    iv?.changeTheme(source, repo.options.value.change(PreferenceKeys.WALLPAPER, enabled))
  }

  fun applyTheme(next: Options) {
    if (next != repo.options.value) {
      repo.configure(next)
    }
  }
}
