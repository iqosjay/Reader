package com.roy.android.reader.modules.settings

import android.content.Context
import android.graphics.Color
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.theme.AppearanceMode
import com.roy.android.reader.modules.theme.appearanceMode
import com.roy.android.reader.parser.TextEncoding
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.PaperTexture
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.theme.Palette

fun Options.palette(context: Context): Palette {
  val primary = number(PreferenceKeys.PRIMARY, Color.WHITE) or Color.BLACK
  val accent = values[PreferenceKeys.THEME_ACCENT]?.toIntOrNull()?.or(Color.BLACK)
  return palette(context, primary, accent)
}

internal fun Options.palette(context: Context, primary: Int, accent: Int?): Palette {
  // AppCompat may still be forcing the previous mode on the activity when previewing "Follow system".
  val dark = Palette.night(context.applicationContext, appearanceMode.value)
  return Palette(primary, accent ?: Palette.accent(context, primary), dark, flag(PreferenceKeys.E_INK))
}

val encodings = listOf(
  TextEncoding.AUTO, TextEncoding.UTF_8, TextEncoding.UTF_16, TextEncoding.UTF_16LE, TextEncoding.UTF_16BE,
  TextEncoding.GBK, TextEncoding.GB18030, TextEncoding.BIG5
)
val markerColors = listOf(0x75ffca28, 0x7554c5a5, 0x7579a8ff, 0x75fa708c)
const val EYE_CARE_TINT = 0x1aff9a36

internal object ColorCode {
  const val PREFIX = "#"
  private const val DIGITS = "[0-9a-fA-F]{6}"
  val full = Regex("$PREFIX$DIGITS")
  val optionalPrefix = Regex("$PREFIX?$DIGITS")
}

// Existing preferences and backups store the ordinal. Append new papers after the current presets.
internal enum class ReadingPaper(
  @get:StringRes val label: Int,
  val color: Int,
  val ink: Int = ReadingStyle.DEFAULT_INK,
  val texture: PaperTexture.Bundled? = null
) {
  WARM_WHITE(R.string.warm_white, 0xfff7f2e7.toInt()),
  WHITE(R.string.white, Color.WHITE),
  SAGE(R.string.sage, 0xffdeeada.toInt()),
  NIGHT(R.string.night, 0xff232629.toInt()),
  OLED(R.string.oled, Color.BLACK),
  PARCHMENT(R.string.parchment, 0xfff1daa7.toInt(), 0xff3d3428.toInt(), PaperTexture.Bundled(R.drawable.paper_parchment))
}

internal val Options.paperPreset: ReadingPaper?
  get() = if (text(PreferenceKeys.TEXTURE).isBlank() && text(PreferenceKeys.CUSTOM_PAPER).isBlank()) {
    ReadingPaper.entries[setting(PreferenceKeys.PAPER)]
  } else {
    null
  }

internal val Options.paperColor get() = number(PreferenceKeys.CUSTOM_PAPER, ReadingPaper.entries[setting(PreferenceKeys.PAPER)].color)
internal val Options.inkColor get() = number(PreferenceKeys.CUSTOM_INK, paperPreset?.ink ?: ReadingStyle.DEFAULT_INK)

data class Setting(
  @get:StringRes val label: Int,
  val default: Int,
  val labels: List<Int> = emptyList(),
  val values: List<Int> = labels.indices.toList(),
  @get:StringRes val unit: Int = R.string.unit_number
) {
  fun display(context: Context, number: Int): String {
    val choice = labels.getOrNull(values.indexOf(number)) ?: 0
    return if (0 == choice) { context.getString(unit, number) } else { context.getString(choice) }
  }

  fun choices(context: Context) = values.map { display(context, it) }
}

private fun range(@StringRes label: Int, default: Int, numbers: IntProgression, @StringRes unit: Int = R.string.unit_dp) =
  Setting(label, default, values = numbers.toList(), unit = unit)

// Display order can change, but saved settings and backups use each mode's ordinal.
internal val turnModes = linkedMapOf(
  Mode.CURL to R.string.turn_curl,
  Mode.COVER to R.string.turn_cover,
  Mode.SLIDE to R.string.turn_slide,
  Mode.ARC to R.string.turn_arc,
  Mode.SCROLL to R.string.turn_scroll,
  Mode.INSTANT to R.string.instant
)

val settings = linkedMapOf(
  PreferenceKeys.THEME_MODE to Setting(
    R.string.appearance_mode, AppearanceMode.FOLLOW_SYSTEM.value, AppearanceMode.entries.map { it.label }, AppearanceMode.entries.map { it.value }
  ),
  PreferenceKeys.SORT to Setting(
    R.string.shelf_sort, 0,
    listOf(R.string.widget_title, R.string.last_import, R.string.book_title, R.string.author, R.string.progress, R.string.manual_sort)
  ),
  PreferenceKeys.TURN_MODE to Setting(R.string.turn_effect, Mode.COVER.ordinal, turnModes.values.toList(), turnModes.keys.map { it.ordinal }),
  PreferenceKeys.TURN_DURATION to range(R.string.animation_duration, 280, 0..600 step 40, R.string.unit_ms),
  PreferenceKeys.AUTO_INTERVAL to range(R.string.auto_interval, 20, 5..120 step 5, R.string.unit_seconds),
  PreferenceKeys.PAPER to Setting(R.string.paper, ReadingPaper.WARM_WHITE.ordinal, ReadingPaper.entries.map { it.label }),
  PreferenceKeys.FONT_SIZE to range(R.string.font_size, 20, 12..48 step 2, R.string.unit_sp),
  PreferenceKeys.TITLE_SIZE to range(R.string.heading_size, ReadingStyle.DEFAULT_TITLE_SIZE, 14..54 step 2, R.string.unit_sp),
  PreferenceKeys.LETTER_SPACING to range(R.string.letter_spacing, 0, -4..24 step 2, R.string.unit_percent),
  PreferenceKeys.LINE_SPACING to range(R.string.line_spacing, 8, 0..32 step 2),
  PreferenceKeys.PARAGRAPH_SPACING to range(R.string.paragraph_spacing, 8, 0..48 step 4),
  PreferenceKeys.INDENT to range(R.string.indent, 2, 0..4, R.string.unit_characters),
  PreferenceKeys.LEFT_MARGIN to range(R.string.left_margin, 24, 0..64 step 4),
  PreferenceKeys.RIGHT_MARGIN to range(R.string.right_margin, 24, 0..64 step 4),
  // Keep the chapter and footer clear of the body, even at the smallest selectable margin.
  PreferenceKeys.TOP_MARGIN to range(R.string.top_margin, 32, 32..80 step 4),
  PreferenceKeys.BOTTOM_MARGIN to range(R.string.bottom_margin, 32, 32..80 step 4),
  PreferenceKeys.CONVERSION to Setting(R.string.conversion, 0, listOf(R.string.original, R.string.to_traditional, R.string.to_simplified)),
  PreferenceKeys.BRIGHTNESS to Setting(R.string.brightness, -1, listOf(R.string.follow_system), listOf(-1) + (5..100 step 5), R.string.unit_percent),
  PreferenceKeys.KEEP_AWAKE to Setting(
    R.string.screen_on, 0, listOf(R.string.follow_system, 0, 0, 0, R.string.always_on), listOf(0, 5, 15, 30, -1), R.string.unit_minutes
  ),
  PreferenceKeys.REST_ALERT to Setting(R.string.rest_alert, 0, listOf(R.string.off), listOf(0, 15, 30, 45, 60), R.string.unit_minutes),
  PreferenceKeys.SPEECH_RATE to range(R.string.speech_speed, 100, 50..250 step 10, R.string.unit_percent),
  PreferenceKeys.SPEECH_PITCH to range(R.string.speech_pitch, 100, 50..200 step 10, R.string.unit_percent),
  PreferenceKeys.SPEECH_TIMER to Setting(R.string.speech_timer, 0, listOf(R.string.off), listOf(0, 10, 20, 30, 60), R.string.unit_minutes)
)

val flags = mapOf(
  PreferenceKeys.E_INK to (R.string.eink to false),
  PreferenceKeys.EYE_CARE to (R.string.eye_care to false),
  PreferenceKeys.SPREAD to (R.string.two_pages to true),
  PreferenceKeys.JUSTIFY to (R.string.justify to true),
  PreferenceKeys.VOLUME_KEYS to (R.string.volume to true),
  PreferenceKeys.IMMERSIVE to (R.string.immersive to true)
)

fun Options.setting(key: String): Int {
  val spec = settings.getValue(key)
  return number(key, spec.default).takeIf { it in spec.values } ?: spec.default
}

internal val Options.turnMode: Mode
  get() = if (flag(PreferenceKeys.E_INK)) { Mode.INSTANT } else { Mode.entries[setting(PreferenceKeys.TURN_MODE)] }

fun Options.rows(context: Context, vararg keys: String): List<Row> = keys.map { key ->
  val spec = settings[key]
  if (null != spec) {
    Row(key, context.getString(spec.label), spec.display(context, setting(key)))
  } else {
    val (label, default) = flags.getValue(key)
    val active = flag(key, default)
    Row(key, context.getString(label), context.getString(if (active) { R.string.enabled } else { R.string.disabled }), checked = active)
  }
}

fun Options.readingRows(context: Context): List<Row> = buildList {
  add(Row(SettingsRowKeys.DISPLAY_HEADER, context.getString(R.string.reading_turns)))
  addAll(rows(
    context, PreferenceKeys.TURN_MODE, PreferenceKeys.TURN_DURATION, PreferenceKeys.AUTO_INTERVAL, PreferenceKeys.VOLUME_KEYS,
    PreferenceKeys.SPREAD, PreferenceKeys.IMMERSIVE, PreferenceKeys.KEEP_AWAKE, PreferenceKeys.REST_ALERT
  ))

  add(Row(SettingsRowKeys.TYPE_HEADER, context.getString(R.string.typography)))
  val font = if (text(PreferenceKeys.FONT).isNotBlank()) { R.string.imported } else { R.string.system_font }
  add(Row(PreferenceKeys.FONT, context.getString(R.string.local_font), context.getString(font)))
  addAll(rows(
    context, PreferenceKeys.FONT_SIZE, PreferenceKeys.TITLE_SIZE, PreferenceKeys.LETTER_SPACING, PreferenceKeys.LINE_SPACING,
    PreferenceKeys.PARAGRAPH_SPACING, PreferenceKeys.INDENT, PreferenceKeys.JUSTIFY,
    PreferenceKeys.LEFT_MARGIN, PreferenceKeys.RIGHT_MARGIN, PreferenceKeys.TOP_MARGIN, PreferenceKeys.BOTTOM_MARGIN
  ))

  add(Row(SettingsRowKeys.COLOR_HEADER, context.getString(R.string.paper_text)))
  addAll(rows(context, PreferenceKeys.PAPER, PreferenceKeys.BRIGHTNESS, PreferenceKeys.EYE_CARE))
  add(Row(PreferenceKeys.TEXTURE, context.getString(R.string.paper_image)))
  add(Row(SettingsRowKeys.PAPER_COLORS, context.getString(R.string.paper_colors)))
  addAll(rows(context, PreferenceKeys.CONVERSION))
  add(Row(PreferenceKeys.RULES, context.getString(R.string.clean), context.getString(R.string.rules_hint)))

  add(Row(SettingsRowKeys.SOUND_HEADER, context.getString(R.string.offline_speech)))
  addAll(rows(context, PreferenceKeys.SPEECH_RATE, PreferenceKeys.SPEECH_PITCH, PreferenceKeys.SPEECH_TIMER))
}

fun Repository.readingStyle(o: Options): ReadingStyle {
  val eink = o.flag(PreferenceKeys.E_INK)
  val dark = o.flag(PreferenceKeys.READING_NIGHT)
  val image = when {
    eink || dark                                -> null
    o.text(PreferenceKeys.TEXTURE).isNotBlank() -> PaperTexture.Imported(texture)
    else                                        -> o.paperPreset?.texture
  }
  val background = when {
    eink -> Color.WHITE
    dark -> Color.BLACK
    else -> o.paperColor
  }
  // Textured pages receive the tint over the image in the reading view.
  val warm = !eink && !dark && null == image && o.flag(PreferenceKeys.EYE_CARE)
  val foreground = o.inkColor
  val paper = if (warm) { ColorUtils.compositeColors(EYE_CARE_TINT, background) } else { background }
  val ink = when {
    eink || dark -> Palette.contrast(paper)
    warm         -> Palette.readable(ColorUtils.compositeColors(EYE_CARE_TINT, foreground), paper)
    else         -> Palette.readable(foreground, paper)
  }
  return ReadingStyle(
    mode = o.turnMode,
    eink = eink,
    font = font.takeIf { o.text(PreferenceKeys.FONT).isNotBlank() },
    paper = paper,
    ink = ink,
    texture = image,
    size = o.setting(PreferenceKeys.FONT_SIZE),
    titleSize = o.setting(PreferenceKeys.TITLE_SIZE),
    letter = o.setting(PreferenceKeys.LETTER_SPACING),
    leading = o.setting(PreferenceKeys.LINE_SPACING),
    paragraph = o.setting(PreferenceKeys.PARAGRAPH_SPACING),
    indent = o.setting(PreferenceKeys.INDENT),
    left = o.setting(PreferenceKeys.LEFT_MARGIN),
    right = o.setting(PreferenceKeys.RIGHT_MARGIN),
    top = o.setting(PreferenceKeys.TOP_MARGIN),
    bottom = o.setting(PreferenceKeys.BOTTOM_MARGIN),
    justify = o.flag(PreferenceKeys.JUSTIFY, true),
    spread = o.flag(PreferenceKeys.SPREAD, true),
    duration = if (eink) { 0 } else { o.setting(PreferenceKeys.TURN_DURATION) },
    conversion = o.setting(PreferenceKeys.CONVERSION),
    rules = o.text(PreferenceKeys.RULES)
  )
}
