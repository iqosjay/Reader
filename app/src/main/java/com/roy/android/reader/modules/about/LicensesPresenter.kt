package com.roy.android.reader.modules.about

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import kotlinx.coroutines.flow.flow

class LicensesPresenter : ListPresenter() {
  override fun rows(repo: Repository, args: Bundle) = flow {
    emit(repo.app.assets.list(LICENSE_DIRECTORY).orEmpty().map { file ->
      val notice = repo.strings.licenseNotice(file)
      Row(LICENSE_ROW_PREFIX + file, notice.component, notice.license)
    })
  }
}
