package com.roy.android.reader.modules.about

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class AboutViewModel : BaseViewModel() {
  val version = MutableStateFlow("")

  fun loadVersion(context: Context) {
    val info = if (Build.VERSION_CODES.TIRAMISU <= Build.VERSION.SDK_INT) {
      context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION")
      context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val name = info.versionName ?: PackageInfoCompat.getLongVersionCode(info).toString()
    version.value = context.getString(R.string.version_name, name)
  }
}
