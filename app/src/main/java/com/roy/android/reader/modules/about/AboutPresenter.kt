package com.roy.android.reader.modules.about

import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.pm.PackageInfoCompat
import com.roy.android.reader.R
import com.roy.android.reader.base.BasePresenter
import com.roy.android.reader.base.IBaseView

interface AboutContract {
  interface IView : IBaseView {
    fun showVersion(version: String)
  }
}

class AboutPresenter : BasePresenter<AboutContract.IView>() {
  fun externalUnavailable(@StringRes message: Int) {
    repo.notice(repo.strings.getString(message))
  }

  override fun onAttach(iv: AboutContract.IView) {
    val context = repo.strings
    val info = if (Build.VERSION_CODES.TIRAMISU <= Build.VERSION.SDK_INT) {
      context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION")
      context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val name = info.versionName ?: PackageInfoCompat.getLongVersionCode(info).toString()
    iv.showVersion(context.getString(R.string.version_name, name))
  }
}
