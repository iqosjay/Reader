package com.roy.android.reader.modules.settings

import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.repo
import com.roy.android.reader.util.choose

suspend fun AppCompatActivity.chooseSetting(key: String) {
  val options = repo.options.value
  flags[key]?.let { (_, default) ->
    repo.configure(key, !options.flag(key, default))
    return
  }
  val spec = settings[key] ?: return
  val index = choose(this, getString(spec.label), spec.choices(this), spec.values.indexOf(options.setting(key)), if ("paper" == key) papers else emptyList())
  val value = spec.values.getOrNull(index) ?: return
  val changed = repo.options.value.change(key, value)
  if ("paper" == key) {
    repo.configure(changed.change("customPaper", "").change("customInk", "").change("readingNight", false).change("texture", ""))
  } else {
    repo.configure(changed)
  }
}
