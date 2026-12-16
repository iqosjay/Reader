package com.roy.android.reader.modules.about

import android.content.Context
import androidx.annotation.StringRes
import com.roy.android.reader.R

internal data class LicenseNotice(val component: String, val license: String)

internal fun Context.licenseNotice(file: String): LicenseNotice {
  fun notice(@StringRes component: Int, @StringRes license: Int) = LicenseNotice(getString(component), getString(license))

  // Several components share the same license, so keep their original notices distinct.
  return when (file) {
    "colors.txt"         -> notice(R.string.component_material_colors, R.string.license_isc)
    "material_icons.txt" -> notice(R.string.component_material_icons, R.string.license_apache_2)
    "noto.txt"           -> notice(R.string.component_noto_sc, R.string.license_sil_ofl_1_1)
    "opencc.txt"         -> notice(R.string.component_opencc, R.string.license_apache_2)
    "roboto.txt"         -> notice(R.string.component_roboto, R.string.license_apache_2)
    else                 -> {
      val component = file.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.titlecase() }
      LicenseNotice(component, getString(R.string.licenses))
    }
  }
}
