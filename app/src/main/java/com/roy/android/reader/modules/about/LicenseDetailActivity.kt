package com.roy.android.reader.modules.about

import android.content.Context
import android.os.Bundle
import android.util.AttributeSet
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.paint
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.theme.Palette

class LicenseDetailActivity(file: String) : BaseActivity<LicenseDetailContract.IView, LicenseDetailPresenter>(
  Bundle().apply { this.putString(EXTRA_FILE, file) }
), LicenseDetailContract.IView {
  private val content get() = contentView as LicenseDetailContentView

  override fun createPresenter() = LicenseDetailPresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(LicenseDetailContentView(context))
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    content.bar.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
  }

  override fun showTitle(license: String, component: String) {
    content.bar.let {
      it.setTitle(license)
      it.setSubtitle(component)
    }
  }

  override fun showBody(text: String?) {
    content.licenseText.text = text ?: getString(R.string.load_failed)
  }

  override fun onPalette(colors: Palette) {
    content.let {
      it.bar.paint(colors)
      it.licenseScroll.setBackgroundColor(colors.background)
      it.licenseText.setTextColor(colors.text)
    }
  }

  private class LicenseDetailContentView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val bar = Actionbar(context).apply { this.id = R.id.bar }
    val licenseScroll = ScrollView(context).apply {
      this.id = R.id.license_scroll
      this.isVerticalScrollBarEnabled = true
    }
    val licenseText = TextView(context).apply {
      this.id = R.id.license_text
      this.textSize = 16f
      val padding = 16.dpi
      setPadding(padding, padding, padding, padding)
      setLineSpacing(4.dpf, 1f)
      setTextIsSelectable(true)
    }

    init {
      orientation = VERTICAL
      addView(bar, MATCH_PARENT, 56.dpi)
      addView(licenseScroll, LayoutParams(MATCH_PARENT, 0, 1f))
      licenseScroll.addView(licenseText, MATCH_PARENT, WRAP_CONTENT)
    }
  }

  companion object {
    const val EXTRA_FILE = "license_file"
  }
}
