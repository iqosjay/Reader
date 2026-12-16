package com.roy.android.reader.modules.about

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.roy.android.reader.common.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LicenseDetailViewModel : BaseViewModel() {
  val title = MutableStateFlow("")
  val component = MutableStateFlow("")
  val body = MutableStateFlow<String?>("")
  private var opened = false

  fun open(context: Context, file: String) {
    context.licenseNotice(file).let {
      title.value = it.license
      component.value = it.component
    }
    if (opened) {
      return
    }
    opened = true
    val assets = context.assets
    viewModelScope.launch {
      body.value = try {
        withContext(Dispatchers.IO) {
          require(file in assets.list("licenses").orEmpty())
          assets.open("licenses/$file").bufferedReader().use { it.readText() }
        }
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        null
      }
    }
  }
}
