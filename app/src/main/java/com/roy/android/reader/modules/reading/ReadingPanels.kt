package com.roy.android.reader.modules.reading

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.round
import com.roy.android.reader.modules.settings.EYE_CARE_TINT
import com.roy.android.reader.modules.settings.FontActivity
import com.roy.android.reader.modules.settings.ReadingPaper
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.chooseSetting
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.modules.speech.SpeechService
import com.roy.android.reader.reader.AutoMode
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal class ReadingPanels(
  page: ReadingActivity,
  private val views: ReadingSurface,
  private val presenter: ReadingPresenter
) {
  var onSpeech: (() -> Unit)? = null
  var onCloseBook: (() -> Unit)? = null

  private val host = page.host
  private val options get() = presenter.options
  private val animator = ReadingPanelAnimator(views)
  private val settings = ReadingSettingsAdapter(presenter).apply {
    this.onOpenPanel = ::openPanel
    this.onOpenFont = { page.presentActivity(FontActivity(), animated = !options.flag(PreferenceKeys.E_INK)) }
    this.onChooseScript = {
      page.viewLifecycleOwner.lifecycleScope.launch {
        host.chooseSetting(PreferenceKeys.CONVERSION, page.viewLifecycleOwner)
      }
    }
    this.onOpenSettings = { page.presentActivity(ReadingSettingsActivity()) }
    this.onStartAuto = ::startAuto
    this.onSpeech = { this@ReadingPanels.onSpeech?.invoke() }
  }
  private val spacing = ReadingSpacingPanel(host, views, presenter)
  private val theme = ReadingThemePanel(page, views, presenter)
  private val sheetPadding = views.run {
    listOf(bottomSheet, brightnessPanel, settingsPanel, themePanel, spacingPanel, speedPanel).associateWith {
      Rect(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom)
    }
  }
  private val surfaces = listOf<View>(views.topSheet) + sheetPadding.keys
  private var colors: SheetColors? = null
  private var useParchment = false
  private var warmPaper = false
  private var speaking = null != SpeechService.spoken.value
  private val selection = object : ViewPager2.OnPageChangeCallback() {
    override fun onPageSelected(position: Int) {
      presenter.settingsPage = position
      dots()
    }
  }

  init {
    views.run {
      reader.let { pageView ->
        pageView.setClickAction { presenter.tap() }
        pageView.onAutoEnd = presenter::stopAuto
        pageView.onPaperChanged = {
          surfaces.forEach { (it.background as? PanelPaperDrawable)?.invalidateSelf() }
        }
      }
      outside.setClickAction { presenter.tap() }
      back.setClickAction { onCloseBook?.invoke() }
      catalog.setClickAction { openPanel(ReadingPanel.CATALOG) }
      light.setClickAction { openPanel(ReadingPanel.BRIGHTNESS) }
      night.setClickAction { presenter.toggleNight() }
      this.settings.setClickAction { openPanel(ReadingPanel.SETTINGS) }
      themeBack.setClickAction { openPanel(ReadingPanel.SETTINGS) }
      spacingBack.setClickAction { openPanel(ReadingPanel.SETTINGS) }
      warm.setBackgroundColor(EYE_CARE_TINT)
      pages.let {
        it.offscreenPageLimit = 1
        it.adapter = this@ReadingPanels.settings
        it.registerOnPageChangeCallback(selection)
      }
      reader.addOnLayoutChangeListener { area, _, _, _, _, _, _, _, _ ->
        val height = area.height - area.paddingTop - area.paddingBottom
        if (0 < height) {
          val half = (height * .54f).roundToInt() + area.paddingBottom
          if (spacingPanel.layoutParams.height != half) {
            spacingPanel.updateLayoutParams<ViewGroup.LayoutParams> { this.height = half }
          }
        }
      }
      brightness.addOnChangeListener { _, value, fromUser ->
        if (fromUser) {
          presenter.setBrightness((value.toInt() + 1) * 5)
        }
      }
      brightness.setLabelFormatter { host.getString(R.string.unit_percent, (it.toInt() + 1) * 5) }
      position.setLabelFormatter { host.getString(R.string.unit_percent, it.toInt()) }
      dimmer.setClickAction { adjustLight(-1) }
      brighter.setClickAction { adjustLight(1) }
      systemLight.setClickAction { presenter.setBrightness(if (systemLight.isChecked) { -1 } else { lightPercent() }) }
      eyeCare.setClickAction { presenter.setEyeCare(eyeCare.isChecked) }
      scroll.setClickAction { presenter.switchMode(AutoMode.SCROLL) }
      cover.setClickAction { presenter.switchMode(AutoMode.COVER) }
      slower.setClickAction { presenter.speed(false) }
      faster.setClickAction { presenter.speed(true) }
      stopAuto.setClickAction { presenter.stopAuto() }
    }
  }

  fun applyInsets(left: Int, top: Int, right: Int, bottom: Int) {
    views.let {
      it.topSheet.setPadding(left, top, right, 0)
      it.bottomArea.setPadding(0, top, 0, 0)
    }
    // Always start from the initial padding. The system may dispatch the same insets repeatedly.
    sheetPadding.forEach { (sheet, base) ->
      sheet.setPadding(base.left + left, base.top, base.right + right, base.bottom + bottom)
    }
  }

  private fun openPanel(panel: ReadingPanel) {
    if (ReadingPanel.THEME == panel) {
      views.themeRestore.isEnabled = false
    }
    presenter.openPanel(panel)
  }

  fun show(controls: ReadingControls) {
    animator.render(controls.panel, presenter.position?.chapter ?: 0, !options.flag(PreferenceKeys.E_INK))
  }

  private fun startAuto() {
    if (presenter.startAuto()) {
      host.stopService(Intent(host, SpeechService::class.java))
    }
  }

  private fun lightPercent(): Int {
    val value = options.setting(PreferenceKeys.BRIGHTNESS)
    if (0 <= value) {
      return value
    }
    val system = Settings.System.getInt(host.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    return (system * 20f / 255).roundToInt().coerceIn(1, 20) * 5
  }

  private fun adjustLight(step: Int) {
    presenter.setBrightness((lightPercent() + 5 * step).coerceIn(5, 100))
  }

  private fun dots() {
    val scheme = colors ?: return
    listOf(views.firstDot, views.secondDot).forEachIndexed { index, view ->
      view.round(if (presenter.settingsPage == index) { scheme.ink } else { scheme.muted }, 4)
    }
  }

  fun speechChanged(active: Boolean) {
    if (speaking != active) {
      speaking = active
      colors?.let { settings.render(options, it, active) }
    }
  }

  fun render(o: Options, style: ReadingStyle) {
    val accent = Palette.readable(o.palette(host).action, style.paper)
    val scheme = SheetColors(style.paper, style.ink, accent)
    val initialPage = if (null == colors) { presenter.settingsPage } else { null }
    val textured = null != style.texture && style.texture == ReadingPaper.PARCHMENT.texture
    val tinted = textured && o.flag(PreferenceKeys.EYE_CARE)
    if (colors != scheme || useParchment != textured || warmPaper != tinted) {
      colors = scheme
      useParchment = textured
      warmPaper = tinted
      paint(scheme)
      dots()
    }
    val onlyModeChanged = settings.render(o, scheme, speaking)
    if (onlyModeChanged) {
      return
    }
    if (null != initialPage) {
      views.pages.setCurrentItem(initialPage, false)
    }
    spacing.render(o, style.paper, style.ink, accent)
    theme.render(o, scheme)
    views.run {
      val dark = o.flag(PreferenceKeys.READING_NIGHT)
      nightIcon.setText(if (dark) { R.string.icon_light } else { R.string.icon_night })
      nightLabel.setText(if (dark) { R.string.reader_day } else { R.string.reader_night })
      night.let {
        it.isEnabled = !style.eink
        it.alpha = if (style.eink) { .48f } else { 1f }
      }
      warm.isVisible = null != style.texture && o.flag(PreferenceKeys.EYE_CARE)
      systemLight.isChecked = 0 > o.setting(PreferenceKeys.BRIGHTNESS)
      eyeCare.let {
        it.isChecked = o.flag(PreferenceKeys.EYE_CARE)
        it.isEnabled = !style.eink && !dark
      }
      if (!brightness.isPressed) {
        brightness.value = (lightPercent() / 5 - 1).coerceIn(0, 19).toFloat()
      }
      val interval = o.setting(PreferenceKeys.AUTO_INTERVAL)
      speed.let {
        it.text = host.getString(R.string.reader_speed, (1500f / interval).roundToInt())
        it.contentDescription = host.getString(R.string.reader_speed_detail, interval)
      }
      slower.isEnabled = 120 > interval
      faster.isEnabled = 5 < interval
      scheme.let {
        it.paint(slower)
        it.paint(faster)
        it.paint(scroll, AutoMode.SCROLL == o.autoMode(), it.paper)
        it.paint(cover, AutoMode.COVER == o.autoMode(), it.paper)
      }
    }
  }

  private fun paint(scheme: SheetColors) {
    fun tint(view: View) {
      when (view) {
        is TextView  -> view.setTextColor(scheme.ink)
        is ViewGroup -> if (view !is ViewPager2 && view !is androidx.recyclerview.widget.RecyclerView) {
          view.children.forEach { tint(it) }
        }
      }
    }
    views.run {
      surfaces.forEach {
        it.background = if (useParchment) {
          PanelPaperDrawable(reader, it, scheme.paper, warmPaper)
        } else {
          ColorDrawable(scheme.paper)
        }
        tint(it)
      }
      val active = ColorStateList.valueOf(scheme.accent)
      val track = ColorStateList.valueOf(scheme.muted)
      listOf(position, brightness).forEach {
        it.thumbTintList = active
        it.trackActiveTintList = active
        it.trackInactiveTintList = track
      }
      val checked = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(scheme.accent, scheme.ink))
      systemLight.buttonTintList = checked
      eyeCare.let {
        it.thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Palette.contrast(scheme.accent), scheme.ink))
        it.trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(scheme.accent, scheme.surface))
      }
      catalogPanel.colors(scheme.paper, scheme.ink, scheme.accent)
    }
  }

  fun release() {
    onSpeech = null
    onCloseBook = null
    views.let { panel ->
      panel.reader.onPaperChanged = null
      panel.pages.let {
        it.unregisterOnPageChangeCallback(selection)
        it.adapter = null
      }
    }
    spacing.release()
    theme.release()
    animator.release()
  }
}
