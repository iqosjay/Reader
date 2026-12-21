package com.roy.android.reader.modules.reading

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.roy.android.reader.R
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.database.Options
import com.roy.android.reader.databinding.ActivityReadingBinding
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
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal class ReadingPanels(
  page: ReadingActivity,
  private val views: ActivityReadingBinding,
  private val model: ReadingViewModel,
  speech: () -> Unit,
  closeBook: () -> Unit
) {
  private val host = page.host
  private val repo = host.repo
  private val options get() = repo.options.value
  private val state get() = model.controls.value
  private val animator = ReadingPanelAnimator(views)
  private val settings = ReadingSettingsAdapter(
    openPanel = ::openPanel,
    openFont = { page.push(FontActivity::class.java, animated = !options.flag("eink")) },
    chooseScript = {
      page.viewLifecycleOwner.lifecycleScope.launch {
        host.chooseSetting("conversion", page.viewLifecycleOwner)
      }
    },
    openSettings = { page.push(ReadingSettingsActivity::class.java) },
    startAuto = ::startAuto,
    speech = speech
  )
  private val spacing = ReadingSpacingPanel(host, views)
  private val theme = ReadingThemePanel(page, views, model)
  private val sheetPadding = views.run {
    listOf(bottom, brightnessPanel, settingsPanel, themePanel, spacingPanel, speedPanel).associateWith {
      Rect(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom)
    }
  }
  private val surfaces = listOf<View>(views.top) + sheetPadding.keys
  private var colors: SheetColors? = null
  private var useParchment = false
  private var warmPaper = false
  private var speaking = null != SpeechService.spoken.value
  private val selection = object : ViewPager2.OnPageChangeCallback() {
    override fun onPageSelected(position: Int) {
      model.settingsPage = position
      dots()
    }
  }

  init {
    views.run {
      reader.setClickAction { model.controls.value = state.tap() }
      reader.onAutoEnd = { stopAuto() }
      reader.onPaperChanged = {
        surfaces.forEach { (it.background as? PanelPaperDrawable)?.invalidateSelf() }
      }
      outside.setClickAction { model.controls.value = state.tap() }
      back.setClickAction { closeBook() }
      catalog.setClickAction { openPanel(ReadingPanel.CATALOG) }
      light.setClickAction { openPanel(ReadingPanel.BRIGHTNESS) }
      night.setClickAction { repo.configure("readingNight", !options.flag("readingNight")) }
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
      brightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(bar: SeekBar) {}
        override fun onStopTrackingTouch(bar: SeekBar) {}
        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
          if (fromUser) {
            repo.configure("brightness", (progress + 1) * 5)
          }
        }
      })
      dimmer.setClickAction { adjustLight(-1) }
      brighter.setClickAction { adjustLight(1) }
      systemLight.setClickAction { repo.configure("brightness", if (systemLight.isChecked) -1 else lightPercent()) }
      eyeCare.setClickAction { repo.configure("eyeCare", eyeCare.isChecked) }
      scroll.setClickAction { switchMode(AutoMode.SCROLL) }
      cover.setClickAction { switchMode(AutoMode.COVER) }
      slower.setClickAction { speed(false) }
      faster.setClickAction { speed(true) }
      stopAuto.setClickAction { stopAuto() }
    }
  }

  fun applyInsets(left: Int, top: Int, right: Int, bottom: Int) {
    views.let {
      it.top.setPadding(left, top, right, 0)
      it.bottomArea.setPadding(0, top, 0, 0)
    }
    // Always start from XML padding. The system may dispatch the same insets repeatedly.
    sheetPadding.forEach { (sheet, base) ->
      sheet.setPadding(base.left + left, base.top, base.right + right, base.bottom + bottom)
    }
  }

  private fun openPanel(panel: ReadingPanel) {
    if (null != state.auto) {
      return
    }
    if (ReadingPanel.THEME == panel) {
      model.previousTheme = options
      views.themeRestore.isEnabled = false
    }
    model.controls.value = ReadingControls(panel)
  }

  fun show(controls: ReadingControls) {
    animator.render(controls.panel, model.position?.chapter ?: 0, !options.flag("eink"))
  }

  private fun startAuto() {
    if (null == model.novel.value) {
      return
    }
    model.controls.value = ReadingControls(auto = options.autoMode())
    host.stopService(Intent(host, SpeechService::class.java))
    repo.notice(host.getString(R.string.reader_speed_tip))
  }

  private fun stopAuto() {
    model.controls.value = ReadingControls()
    repo.notice(host.getString(R.string.auto_stopped))
  }

  private fun switchMode(mode: AutoMode) {
    if (ReadingPanel.SPEED == state.panel) {
      model.controls.value = state.copy(auto = mode)
      repo.configure("autoMode", mode.name)
    }
  }

  fun speed(faster: Boolean) {
    val seconds = (options.setting("auto") + if (faster) -5 else 5).coerceIn(5, 120)
    if (seconds != options.setting("auto")) {
      repo.configure("auto", seconds)
    }
    if (!state.paused) {
      repo.notice(host.getString(R.string.reader_speed_detail, seconds))
    }
  }

  private fun lightPercent(): Int {
    val value = options.setting("brightness")
    if (0 <= value) {
      return value
    }
    val system = Settings.System.getInt(host.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    return (system * 20f / 255).roundToInt().coerceIn(1, 20) * 5
  }

  private fun adjustLight(step: Int) {
    repo.configure("brightness", (lightPercent() + 5 * step).coerceIn(5, 100))
  }

  private fun dots() {
    val scheme = colors ?: return
    listOf(views.firstDot, views.secondDot).forEachIndexed { index, view ->
      view.round(if (model.settingsPage == index) scheme.ink else scheme.muted, 4)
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
    val initialPage = if (null == colors) model.settingsPage else null
    val textured = null != style.texture && style.texture == ReadingPaper.PARCHMENT.texture
    val tinted = textured && o.flag("eyeCare")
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
      val dark = o.flag("readingNight")
      nightIcon.setText(if (dark) R.string.icon_light else R.string.icon_night)
      nightLabel.setText(if (dark) R.string.reader_day else R.string.reader_night)
      night.isEnabled = !style.eink
      night.alpha = if (style.eink) .48f else 1f
      warm.isVisible = null != style.texture && o.flag("eyeCare")
      systemLight.isChecked = 0 > o.setting("brightness")
      eyeCare.isChecked = o.flag("eyeCare")
      eyeCare.isEnabled = !style.eink && !dark
      if (!brightness.isPressed) {
        brightness.progress = lightPercent() / 5 - 1
      }
      val interval = o.setting("auto")
      speed.let {
        it.text = host.getString(R.string.reader_speed, (1500f / interval).roundToInt())
        it.contentDescription = host.getString(R.string.reader_speed_detail, interval)
      }
      slower.isEnabled = 120 > interval
      faster.isEnabled = 5 < interval
      scheme.paint(slower)
      scheme.paint(faster)
      scheme.paint(scroll, AutoMode.SCROLL == o.autoMode(), scheme.paper)
      scheme.paint(cover, AutoMode.COVER == o.autoMode(), scheme.paper)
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
        it.background = if (useParchment) PanelPaperDrawable(reader, it, scheme.paper, warmPaper) else ColorDrawable(scheme.paper)
        tint(it)
      }
      val active = ColorStateList.valueOf(scheme.accent)
      val track = ColorStateList.valueOf(scheme.muted)
      listOf(position, brightness).forEach {
        it.thumbTintList = active
        it.progressTintList = active
        it.progressBackgroundTintList = track
      }
      val checked = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(scheme.accent, scheme.ink))
      systemLight.buttonTintList = checked
      eyeCare.let {
        it.thumbTintList = checked
        it.trackTintList = checked.withAlpha(96)
      }
      catalogPanel.colors(scheme.paper, scheme.ink, scheme.accent)
    }
  }

  fun release() {
    views.reader.onPaperChanged = null
    views.pages.let {
      it.unregisterOnPageChangeCallback(selection)
      it.adapter = null
    }
    spacing.release()
    theme.release()
    animator.release()
  }
}
