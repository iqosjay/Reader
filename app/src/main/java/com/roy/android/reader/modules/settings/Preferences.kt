package com.roy.android.reader.modules.settings

import android.content.Context
import android.graphics.Color
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.theme.ThemeColors
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.PaperTexture
import com.roy.android.reader.reader.ReadingStyle
import com.roy.android.reader.theme.Palette

fun Options.palette(context: Context): Palette {
  val dark = Palette.night(context, number("night"))
  val primary = number("primary", context.getColor(R.color.brand))
  val accent = ThemeColors.accent(primary, dark)
  return Palette(primary, accent, dark, flag("eink"))
}

val encodings = listOf("", "UTF-8", "UTF-16", "UTF-16LE", "UTF-16BE", "GBK", "GB18030", "Big5")
val markerColors = listOf(0x75ffca28, 0x7554c5a5, 0x7579a8ff, 0x75fa708c)
const val EYE_CARE_TINT = 0x1aff9a36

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
  get() = if (text("texture").isBlank() && text("customPaper").isBlank()) ReadingPaper.entries[setting("paper")] else null

internal val Options.paperColor get() = number("customPaper", ReadingPaper.entries[setting("paper")].color)
internal val Options.inkColor get() = number("customInk", paperPreset?.ink ?: ReadingStyle.DEFAULT_INK)

data class Setting(
  @get:StringRes val label: Int,
  val default: Int,
  val labels: List<Int> = emptyList(),
  val values: List<Int> = labels.indices.toList(),
  @get:StringRes val unit: Int = R.string.unit_number
) {
  fun display(context: Context, number: Int): String {
    val choice = labels.getOrNull(values.indexOf(number)) ?: 0
    return if (0 == choice) context.getString(unit, number) else context.getString(choice)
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
  "night" to Setting(R.string.appearance_mode, 0, listOf(R.string.follow_system, R.string.light, R.string.dark)),
  "sort" to Setting(R.string.shelf_sort, 0, listOf(R.string.widget_title, R.string.last_import, R.string.book_title, R.string.author, R.string.progress, R.string.manual_sort)),
  "mode" to Setting(R.string.turn_effect, Mode.COVER.ordinal, turnModes.values.toList(), turnModes.keys.map { it.ordinal }),
  "speed" to range(R.string.animation_duration, 280, 0..600 step 40, R.string.unit_ms),
  "auto" to range(R.string.auto_interval, 20, 5..120 step 5, R.string.unit_seconds),
  "paper" to Setting(R.string.paper, ReadingPaper.WARM_WHITE.ordinal, ReadingPaper.entries.map { it.label }),
  "size" to range(R.string.font_size, 20, 12..48 step 2, R.string.unit_sp),
  "title" to range(R.string.heading_size, ReadingStyle.DEFAULT_TITLE_SIZE, 14..54 step 2, R.string.unit_sp),
  "letter" to range(R.string.letter_spacing, 0, -4..24 step 2, R.string.unit_percent),
  "leading" to range(R.string.line_spacing, 8, 0..32 step 2),
  "paragraph" to range(R.string.paragraph_spacing, 8, 0..48 step 4),
  "indent" to range(R.string.indent, 2, 0..4, R.string.unit_characters),
  "left" to range(R.string.left_margin, 24, 0..64 step 4),
  "right" to range(R.string.right_margin, 24, 0..64 step 4),
  // Keep the chapter and footer clear of the body, even at the smallest selectable margin.
  "top" to range(R.string.top_margin, 32, 32..80 step 4),
  "bottom" to range(R.string.bottom_margin, 32, 32..80 step 4),
  "conversion" to Setting(R.string.conversion, 0, listOf(R.string.original, R.string.to_traditional, R.string.to_simplified)),
  "brightness" to Setting(R.string.brightness, -1, listOf(R.string.follow_system), listOf(-1) + (5..100 step 5), R.string.unit_percent),
  "awake" to Setting(R.string.screen_on, 0, listOf(R.string.follow_system, 0, 0, 0, R.string.always_on), listOf(0, 5, 15, 30, -1), R.string.unit_minutes),
  "rest" to Setting(R.string.rest_alert, 0, listOf(R.string.off), listOf(0, 15, 30, 45, 60), R.string.unit_minutes),
  "rate" to range(R.string.speech_speed, 100, 50..250 step 10, R.string.unit_percent),
  "pitch" to range(R.string.speech_pitch, 100, 50..200 step 10, R.string.unit_percent),
  "timer" to Setting(R.string.speech_timer, 0, listOf(R.string.off), listOf(0, 10, 20, 30, 60), R.string.unit_minutes)
)

val flags = mapOf(
  "eink" to (R.string.eink to false),
  "eyeCare" to (R.string.eye_care to false),
  "spread" to (R.string.two_pages to true),
  "justify" to (R.string.justify to true),
  "volume" to (R.string.volume to true),
  "immersive" to (R.string.immersive to true)
)

fun Options.setting(key: String): Int {
  val spec = settings.getValue(key)
  return number(key, spec.default).takeIf { it in spec.values } ?: spec.default
}

internal val Options.turnMode: Mode
  get() = if (flag("eink")) Mode.INSTANT else Mode.entries[setting("mode")]

fun Options.rows(context: Context, vararg keys: String): List<Row> = keys.map { key ->
  val spec = settings[key]
  if (null != spec) {
    Row(key, context.getString(spec.label), spec.display(context, setting(key)))
  } else {
    val (label, default) = flags.getValue(key)
    val active = flag(key, default)
    Row(key, context.getString(label), context.getString(if (active) R.string.enabled else R.string.disabled), checked = active)
  }
}

fun Options.readingRows(context: Context) = listOf(Row("#display", context.getString(R.string.reading_turns))) +
  rows(context, "mode", "speed", "auto", "volume", "spread", "immersive", "awake", "rest") +
  listOf(Row("#type", context.getString(R.string.typography)), Row("font", context.getString(R.string.local_font), if (text("font").isNotBlank()) context.getString(R.string.imported) else context.getString(R.string.system_font))) +
  rows(context, "size", "title", "letter", "leading", "paragraph", "indent", "justify", "left", "right", "top", "bottom") +
  listOf(Row("#color", context.getString(R.string.paper_text))) + rows(context, "paper", "brightness", "eyeCare") +
  listOf(Row("texture", context.getString(R.string.paper_image)), Row("paperColors", context.getString(R.string.paper_colors))) +
  rows(context, "conversion") + listOf(Row("rules", context.getString(R.string.clean), context.getString(R.string.rules_hint)),
    Row("#sound", context.getString(R.string.offline_speech))) + rows(context, "rate", "pitch", "timer")

fun Repository.readingStyle(o: Options): ReadingStyle {
  val eink = o.flag("eink")
  val dark = o.flag("readingNight")
  val image = when {
    eink || dark                   -> null
    o.text("texture").isNotBlank() -> PaperTexture.Imported(texture)
    else                           -> o.paperPreset?.texture
  }
  val background = when {
    eink -> Color.WHITE
    dark -> Color.BLACK
    else -> o.paperColor
  }
  // Textured pages receive the tint over the image in the reading view.
  val warm = !eink && !dark && null == image && o.flag("eyeCare")
  val foreground = o.inkColor
  val paper = if (warm) ColorUtils.compositeColors(EYE_CARE_TINT, background) else background
  val ink = when {
    eink || dark -> Palette.contrast(paper)
    warm         -> Palette.readable(ColorUtils.compositeColors(EYE_CARE_TINT, foreground), paper)
    else         -> Palette.readable(foreground, paper)
  }
  return ReadingStyle(
    mode = o.turnMode,
    eink = eink,
    font = font.takeIf { o.text("font").isNotBlank() },
    paper = paper,
    ink = ink,
    texture = image,
    size = o.setting("size"),
    titleSize = o.setting("title"),
    letter = o.setting("letter"),
    leading = o.setting("leading"),
    paragraph = o.setting("paragraph"),
    indent = o.setting("indent"),
    left = o.setting("left"),
    right = o.setting("right"),
    top = o.setting("top"),
    bottom = o.setting("bottom"),
    justify = o.flag("justify", true),
    spread = o.flag("spread", true),
    duration = if (eink) 0 else o.setting("speed"),
    conversion = o.setting("conversion"),
    rules = o.text("rules")
  )
}
