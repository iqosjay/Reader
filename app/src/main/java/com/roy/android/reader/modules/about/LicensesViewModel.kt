package com.roy.android.reader.modules.about

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.flow

class LicensesViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    emit(repo.app.assets.list("licenses").orEmpty().map { file ->
      val notice = repo.strings.licenseNotice(file)
      Row("license:$file", notice.component, notice.license)
    })
  }
}
