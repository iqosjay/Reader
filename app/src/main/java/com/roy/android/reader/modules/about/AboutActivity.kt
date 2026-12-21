package com.roy.android.reader.modules.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import com.google.android.material.button.MaterialButton
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.paint
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.theme.Palette

private const val MAILTO_SCHEME = "mailto:"
private const val HTTPS_SCHEME = "https:"

class AboutActivity : BaseActivity<AboutContract.IView, AboutPresenter>(), AboutContract.IView {
  private val content get() = contentView as AboutContentView

  override fun createPresenter() = AboutPresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(AboutContentView(context))
  }

  override fun showVersion(version: String) {
    content.aboutVersion.text = version
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    super.onViewCreated(savedInstanceState)
    content.let { views ->
      views.bar.navigation(R.drawable.ic_scanner_back, getString(R.string.back)) { finish() }
      val address = getString(R.string.about_email_address)
      views.aboutEmail.let { button ->
        button.contentDescription = getString(R.string.about_email_action, address)
        button.setClickAction {
          val email = Intent(Intent.ACTION_SENDTO, (MAILTO_SCHEME + address).toUri())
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
            this.selector = Intent(Intent.ACTION_VIEW, HTTPS_SCHEME.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
          }
          openExternal(browser, R.string.about_browser_unavailable)
        }
      }
      views.aboutLicenses.setClickAction {
        presentActivity(LicensesActivity())
      }
    }
  }

  private fun openExternal(target: Intent, @StringRes unavailable: Int) {
    try {
      host.startActivity(target)
    } catch (x: Throwable) {
      if (x !is ActivityNotFoundException && x !is SecurityException) {
        throw x
      }
      presenter.externalUnavailable(unavailable)
    }
  }

  override fun onPalette(colors: Palette) {
    content.let { views ->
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

  private class AboutContentView(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val bar = Actionbar(context).apply {
      this.id = R.id.bar
      setTitle(context.getString(R.string.about))
    }
    val aboutScroll = ScrollView(context).apply {
      this.id = R.id.about_scroll
      this.isFillViewport = true
    }
    private val body = LinearLayout(context).apply {
      this.orientation = VERTICAL
      this.gravity = Gravity.CENTER_HORIZONTAL
      setPadding(16.dpi, 48.dpi, 16.dpi, 24.dpi)
    }
    val aboutName = TextView(context).apply {
      this.id = R.id.about_name
      this.gravity = Gravity.CENTER
      this.textSize = 24f
      setTypeface(typeface, Typeface.BOLD)
      setText(R.string.app_name)
    }
    val aboutVersion = TextView(context).apply {
      this.id = R.id.about_version
      this.gravity = Gravity.CENTER
      this.textSize = 14f
    }
    val aboutEmail = action(R.id.about_email, R.string.about_email_address, R.drawable.ic_about_email)
    val aboutGithub = action(R.id.about_github, R.string.about_github_url, R.drawable.ic_about_link)
    val aboutLicenses = action(R.id.about_licenses, R.string.licenses, R.drawable.ic_open_source_licenses)

    init {
      orientation = VERTICAL
      addView(bar, MATCH_PARENT, 56.dpi)
      addView(aboutScroll, LayoutParams(MATCH_PARENT, 0, 1f))
      aboutScroll.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
      val icon = ImageView(context).apply {
        this.id = R.id.about_icon
        this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setImageResource(R.drawable.reader_icon)
      }
      body.let {
        it.addView(icon, 96.dpi, 96.dpi)
        it.addView(aboutName, row(16))
        it.addView(aboutVersion, row(4))
        it.addView(aboutEmail, row(24))
        it.addView(aboutGithub, row(8))
        it.addView(aboutLicenses, row(8))
      }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
      // Keep contact rows at most 480 dp wide after the two 16 dp margins.
      val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
      body.layoutParams.width = if (available > 512.dpi) 512.dpi else MATCH_PARENT
      super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun row(margin: Int) = LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
      this.topMargin = margin.dpi
    }

    private fun action(@IdRes actionId: Int, @StringRes label: Int, @DrawableRes iconId: Int) =
      MaterialButton(ContextThemeWrapper(context, R.style.AboutActionTheme)).apply {
        this.id = actionId
        setText(label)
        setIconResource(iconId)
        if (R.id.about_licenses != actionId) {
          this.textDirection = TEXT_DIRECTION_LTR
        }
      }
  }
}
