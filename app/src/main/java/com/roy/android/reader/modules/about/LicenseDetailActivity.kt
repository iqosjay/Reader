package com.roy.android.reader.modules.about

import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.databinding.ActivityLicenseDetailBinding
import com.roy.android.reader.modules.ReaderActivity
import com.roy.android.reader.modules.paint
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette

class LicenseDetailActivity : ReaderActivity<LicenseDetailViewModel, ActivityLicenseDetailBinding>() {
  override val layout = R.layout.activity_license_detail
  override val model = LicenseDetailViewModel::class.java

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val file = intent.getStringExtra(EXTRA_FILE).orEmpty()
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
