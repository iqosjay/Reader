package com.roy.android.reader.modules.about

import android.content.Context
import androidx.annotation.StringRes
import com.roy.android.reader.R

private const val COLORS_NOTICE = "colors.txt"
private const val MATERIAL_ICONS_NOTICE = "material_icons.txt"
private const val NOTO_NOTICE = "noto.txt"
private const val OPENCC_NOTICE = "opencc.txt"
private const val ROBOTO_NOTICE = "roboto.txt"

internal const val LICENSE_DIRECTORY = "licenses"
internal const val LICENSE_ROW_PREFIX = "license:"

internal data class LicenseNotice(val component: String, val license: String)

internal fun Context.licenseNotice(file: String): LicenseNotice {
  fun notice(@StringRes component: Int, @StringRes license: Int) = LicenseNotice(getString(component), getString(license))

  // Several components share the same license, so keep their original notices distinct.
  return when (file) {
    COLORS_NOTICE         -> notice(R.string.component_material_colors, R.string.license_isc)
    MATERIAL_ICONS_NOTICE -> notice(R.string.component_material_icons, R.string.license_apache_2)
    NOTO_NOTICE           -> notice(R.string.component_noto_sc, R.string.license_sil_ofl_1_1)
    OPENCC_NOTICE         -> notice(R.string.component_opencc, R.string.license_apache_2)
    ROBOTO_NOTICE         -> notice(R.string.component_roboto, R.string.license_apache_2)
    else                  -> {
      val component = file.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.titlecase() }
      LicenseNotice(component, getString(R.string.licenses))
    }
  }
}
