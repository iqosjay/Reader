package com.roy.android.reader.modules.settings

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.LifecycleOwner
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.reading.withPaper
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose

suspend fun AppCompatActivity.chooseSetting(key: String, owner: LifecycleOwner) {
  val options = repo.options.value
  flags[key]?.let { (_, default) ->
    repo.configure(key, !options.flag(key, default))
    return
  }
  val spec = settings[key] ?: return
  val colors = if (PreferenceKeys.PAPER == key) { ReadingPaper.entries.map { it.color } } else { emptyList() }
  val index = choose(owner, getString(spec.label), spec.choices(this), spec.values.indexOf(options.setting(key)), colors)
  val value = spec.values.getOrNull(index) ?: return
  val current = repo.options.value
  repo.configure(if (PreferenceKeys.PAPER == key) { current.withPaper(value) } else { current.change(key, value) })
}
