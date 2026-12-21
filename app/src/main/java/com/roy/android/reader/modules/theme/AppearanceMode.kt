package com.roy.android.reader.modules.theme

import androidx.annotation.StringRes
import com.roy.android.reader.R
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys

// These values also appear in existing backups. Keep them independent of the display order.
internal enum class AppearanceMode(val value: Int, @get:StringRes val label: Int) {
  FOLLOW_SYSTEM(0, R.string.follow_system),
  LIGHT(1, R.string.light),
  DARK(2, R.string.dark);

  companion object {
    fun from(value: Int) = entries.firstOrNull { value == it.value } ?: FOLLOW_SYSTEM

    fun toggle(dark: Boolean) = if (dark) { LIGHT } else { DARK }
  }
}

internal val Options.appearanceMode get() = AppearanceMode.from(number(PreferenceKeys.THEME_MODE))
