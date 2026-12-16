package com.roy.android.reader.modules.about

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.databinding.ActivityAboutBinding
import com.roy.android.reader.modules.ReaderActivity
import com.roy.android.reader.modules.paint
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette

class AboutActivity : ReaderActivity<AboutViewModel, ActivityAboutBinding>() {
  override val layout = R.layout.activity_about
  override val model = AboutViewModel::class.java

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    viewModel.loadVersion(this)
    binding.let { views ->
      views.vm = viewModel
      views.bar.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
      val address = getString(R.string.about_email_address)
      views.aboutEmail.let { button ->
        button.contentDescription = getString(R.string.about_email_action, address)
        button.setClickAction {
          val email = Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
          openExternal(email, R.string.about_email_unavailable)
        }
      }
      val repositoryURL = getString(R.string.about_github_url)
      views.aboutGithub.let { button ->
        button.contentDescription = getString(R.string.about_github_action, repositoryURL)
        button.setClickAction {
          val browser = Intent(Intent.ACTION_VIEW, repositoryURL.toUri()).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            // Resolve a generic HTTPS handler so a GitHub app link cannot take over the browser action.
            this.selector = Intent(Intent.ACTION_VIEW, "https:".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
          }
          openExternal(browser, R.string.about_browser_unavailable)
        }
      }
      views.aboutLicenses.setClickAction {
        startActivity(Intent(this, LicensesActivity::class.java))
      }
    }
  }

  private fun openExternal(target: Intent, @StringRes unavailable: Int) {
    try {
      startActivity(target)
    } catch (x: Throwable) {
      if (x !is ActivityNotFoundException && x !is SecurityException) {
        throw x
      }
      repo.notice(getString(unavailable))
    }
  }

  override fun onPalette(colors: Palette) {
    binding.let { views ->
      views.bar.paint(colors)
      views.aboutScroll.setBackgroundColor(colors.background)
      views.aboutName.setTextColor(colors.text)
      views.aboutVersion.setTextColor(colors.muted)
      val icon = ColorStateList.valueOf(Palette.readable(colors.action, colors.surface))
      val surface = ColorStateList.valueOf(colors.surface)
      val ripple = ColorStateList.valueOf(ColorUtils.setAlphaComponent(colors.text, 32))
      listOf(views.aboutEmail, views.aboutGithub, views.aboutLicenses).forEach { button ->
        button.setTextColor(colors.text)
        button.iconTint = icon
        button.backgroundTintList = surface
        button.rippleColor = ripple
      }
    }
  }
}
