package com.roy.android.reader.modules.about

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.paint
import com.roy.android.reader.databinding.ActivityLicenseDetailBinding
import com.roy.android.reader.theme.Palette

class LicenseDetailActivity : BaseActivity<LicenseDetailViewModel, ActivityLicenseDetailBinding>() {
  override val layoutId = R.layout.activity_license_detail
  override val modelClass = LicenseDetailViewModel::class.java

  override fun onPageCreated(savedInstanceState: Bundle?) {
    super.onPageCreated(savedInstanceState)
    val file = args.getString(EXTRA_FILE).orEmpty()
    binding.let { views ->
      views.vm = viewModel
      views.bar.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
    }
    viewModel.open(repo.strings, file)
  }

  override fun onPalette(colors: Palette) {
    binding.let {
      it.bar.paint(colors)
      it.licenseScroll.setBackgroundColor(colors.background)
      it.licenseText.setTextColor(colors.text)
    }
  }

  companion object {
    const val EXTRA_FILE = "license_file"
  }
}
