package com.roy.android.reader.modules.settings

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.flow

class LicensesViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    emit(repo.app.assets.list("licenses").orEmpty().map {
      Row("license:$it", it.substringBeforeLast('.'))
    })
  }
}
