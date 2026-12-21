package com.roy.android.reader.modules.about

import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

interface LicenseDetailContract {
  interface IView : IBaseView {
    fun showTitle(license: String, component: String)
    fun showBody(text: String?)
  }
}

class LicenseDetailPresenter : BasePresenter<LicenseDetailContract.IView>() {
  private val file get() = args.getString(LicenseDetailActivity.EXTRA_FILE).orEmpty()

  // Keep the read across rotation, but never retain a stopped page to deliver it.
  private val body by lazy {
    val assets = repo.app.assets
    val name = file
    scope.async(Dispatchers.IO) {
      try {
        require(name in assets.list(LICENSE_DIRECTORY).orEmpty())
        assets.open("$LICENSE_DIRECTORY/$name").bufferedReader().use { it.readText() }
      } catch (x: Throwable) {
        if (x is CancellationException || x is Error) {
          throw x
        }
        null
      }
    }
  }

  override fun onAttach(iv: LicenseDetailContract.IView) {
    val notice = repo.strings.licenseNotice(file)
    iv.showTitle(notice.license, notice.component)
    observe {
      val text = body.await()
      this@LicenseDetailPresenter.iv?.showBody(text)
    }
  }
}
