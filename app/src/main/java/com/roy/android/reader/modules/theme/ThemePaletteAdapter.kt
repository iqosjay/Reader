package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.modules.library.rowIcon
import com.roy.android.reader.modules.library.rowRipple
import com.roy.android.reader.modules.library.rowText
import com.roy.android.reader.theme.Palette

internal enum class ThemeRow { PREVIEW, CURATED, PRESET, PERSONAL, CREATE, SAVED }

internal data class ThemePaletteEntry(val row: ThemeRow, val choice: ThemeChoice? = null)

internal class ThemePaletteAdapter(
  private val create: () -> Unit,
  private val manage: (ThemeChoice) -> Unit,
  private val select: (ThemeChoice, View) -> Unit
) : BaseListAdapter<ThemePaletteEntry, ThemePaletteAdapter.Holder>() {
  class Holder(view: View) : RecyclerView.ViewHolder(view)

  private var selected: ThemeChoice? = null
  private lateinit var palette: Palette

  override fun key(data: ThemePaletteEntry) = data.row.name + (data.choice?.let { it.id ?: it.primary.toString() }.orEmpty())

  fun isPreset(position: Int) = ThemeRow.PRESET == item(position).row

  override fun getItemViewType(position: Int) = item(position).row.ordinal

  fun render(choices: List<ThemeChoice>, active: ThemeChoice?, colors: Palette) {
    val rows = buildList {
      add(ThemePaletteEntry(ThemeRow.PREVIEW))
      add(ThemePaletteEntry(ThemeRow.CURATED))
      choices.filter { null == it.id }.forEach { add(ThemePaletteEntry(ThemeRow.PRESET, it)) }
      add(ThemePaletteEntry(ThemeRow.PERSONAL))
      add(ThemePaletteEntry(ThemeRow.CREATE))
      choices.filter { null != it.id }.forEach { add(ThemePaletteEntry(ThemeRow.SAVED, it)) }
    }
    val previous = selected
    val repaint = !::palette.isInitialized || palette.brand != colors.brand || palette.action != colors.action ||
      palette.background != colors.background || palette.eink != colors.eink
    palette = colors
    selected = active
    updateItems(rows)
    for ((index, entry) in rows.withIndex()) {
      if (repaint || (previous != active && null != entry.choice && (entry.choice == previous || entry.choice == active))) {
        notifyItemChanged(index)
      }
    }
  }

  private fun newRow(context: Context, type: ThemeRow): View = when (type) {
    ThemeRow.PREVIEW                      -> ThemeBookshelfPreview(context).apply {
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
      this.contentDescription = context.getString(R.string.theme_preview)
    }
    ThemeRow.PRESET, ThemeRow.SAVED       -> ThemeCell(context).apply { this.configure(ThemeRow.SAVED == type) }
    ThemeRow.CURATED, ThemeRow.PERSONAL   -> context.rowText(View.NO_ID, 14, bold = true).apply {
      this.setText(if (ThemeRow.CURATED == type) { R.string.theme_curated } else { R.string.theme_personal })
      this.gravity = Gravity.CENTER_VERTICAL
      this.minHeight = 44.dpi
      ViewCompat.setAccessibilityHeading(this, true)
    }
    ThemeRow.CREATE                       -> context.rowText(View.NO_ID, 16).apply {
      this.setText(R.string.theme_new)
      this.gravity = Gravity.CENTER_VERTICAL
      this.minHeight = 56.dpi
      this.compoundDrawablePadding = 20.dpi
      this.setPaddingRelative(12.dpi, 0, 12.dpi, 0)
      this.background = context.rowRipple()
      this.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add, 0, 0, 0)
    }
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val row = newRow(parent.context, ThemeRow.entries[viewType])
    row.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    return Holder(row)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    val entry = item(position)
    val row = holder.itemView
    paint(row, entry, palette, selected)
    when {
      ThemeRow.CREATE == entry.row -> row.setClickAction { create() }
      row is ThemeCell             -> {
        val choice = requireNotNull(entry.choice)
        row.setClickAction(key(entry)) { select(choice, it) }
        row.more?.setClickAction(key(entry)) { manage(choice) }
      }
    }
  }

  private fun paint(row: View, entry: ThemePaletteEntry, colors: Palette, active: ThemeChoice?) {
    when (row) {
      is ThemeBookshelfPreview -> row.bind(colors)
      is ThemeCell             -> row.bind(requireNotNull(entry.choice), colors, active == entry.choice)
      is TextView              -> {
        val createRow = ThemeRow.CREATE == entry.row
        row.setTextColor(if (createRow) { colors.text } else { colors.actionText })
        if (createRow) {
          row.compoundDrawablesRelative[0]?.mutate()?.setTint(colors.actionIcon)
        }
      }
    }
  }

  // Keep the live scroll position and the unchanged preset circles. Only copy visible changes.
  fun addPreviewRows(layer: FrameLayout, list: RecyclerView, colors: Palette, active: ThemeChoice? = selected, changingMode: Boolean = false): View? {
    val viewport = FrameLayout(list.context)
    var check: View? = null
    for (row in list.children) {
      val index = list.getChildAdapterPosition(row)
      if (index !in 0 until itemCount || 0 >= row.bottom || list.height <= row.top) {
        continue
      }
      val entry = item(index)
      val changed = selected != active && null != entry.choice && (entry.choice == selected || entry.choice == active)
      if (!changed && ThemeRow.PRESET == entry.row && row is ThemeCell) {
        if (changingMode) {
          // Opaque captions keep the other mode's text from showing through the moving layer.
          row.previewCaption(viewport, colors)
        }
        continue
      }
      val copy = newRow(list.context, entry.row)
      paint(copy, entry, colors, active)
      copy.setBackgroundColor(colors.background)
      viewport.addView(copy, previewBounds(row.left, row.top, row.width, row.height))
      if (changed && active == entry.choice) {
        check = copy
      }
    }
    if (0 < viewport.childCount) {
      layer.addView(viewport, previewBounds(list.left, list.top, list.width, list.height))
    }
    return check
  }

  private class ThemeCell(
    context: Context,
    attrs: AttributeSet?,
    defStyleAttr: Int,
    defStyleRes: Int
  ) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val circle = ImageView(context).apply {
      this.id = R.id.swatch_circle
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      this.scaleType = ImageView.ScaleType.CENTER
    }
    private val dot = View(context)
    private val name = context.rowText(NO_ID, 12, lines = 1)
    var more: TextView? = null
      private set

    fun configure(saved: Boolean) {
      gravity = Gravity.CENTER
      orientation = if (saved) { HORIZONTAL } else { VERTICAL }
      minimumHeight = if (saved) { 64.dpi } else { 84.dpi }
      isFocusable = true
      background = context.rowRipple()
      val pair = FrameLayout(context).apply {
        this.addView(circle, FrameLayout.LayoutParams(44.dpi, 44.dpi, Gravity.CENTER))
        this.addView(dot, FrameLayout.LayoutParams(18.dpi, 18.dpi, Gravity.END or Gravity.BOTTOM))
      }
      addView(pair, 52.dpi, 52.dpi)
      if (saved) {
        name.let {
          it.textSize = 16f
          it.setPaddingRelative(16.dpi, 0, 8.dpi, 0)
        }
        addView(name, LayoutParams(0, WRAP_CONTENT, 1f))
        more = context.rowIcon(NO_ID, R.string.icon_more).also {
          it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
          it.isFocusable = true
          it.background = context.rowRipple()
          addView(it, 48.dpi, 48.dpi)
        }
      } else {
        name.gravity = Gravity.CENTER
        addView(name, MATCH_PARENT, WRAP_CONTENT)
      }
    }

    private fun disc(fill: Int, border: Int, thickness: Int) = GradientDrawable().apply {
      this.shape = GradientDrawable.OVAL
      this.setColor(fill)
      this.setStroke(thickness, border)
    }

    fun previewCaption(viewport: FrameLayout, colors: Palette) {
      val copy = context.rowText(NO_ID, 12, lines = 1).apply {
        this.gravity = Gravity.CENTER
        this.text = name.text
        this.setTextColor(colors.text)
        this.setBackgroundColor(colors.background)
      }
      viewport.addView(copy, previewBounds(left + name.left, top + name.top, name.width, name.height))
    }

    fun bind(choice: ThemeChoice, colors: Palette, checked: Boolean) {
      val ink = Palette.onSwatch(choice.primary)
      circle.let {
        it.background = disc(choice.primary, ColorUtils.setAlphaComponent(ink, 76), 1.dpi)
        it.setImageResource(if (checked) { R.drawable.ic_palette_check } else { 0 })
        it.setColorFilter(ink)
      }
      val accent = choice.accent ?: Palette.accent(context, choice.primary)
      dot.background = disc(accent, ColorUtils.setAlphaComponent(Palette.onSwatch(accent), 88), 1.dpi)
      name.let {
        it.text = choice.name
        it.setTextColor(colors.text)
      }
      more?.let {
        it.setTextColor(colors.actionIcon)
        it.contentDescription = context.getString(R.string.theme_manage, choice.name)
      }
      isSelected = checked
      TooltipCompat.setTooltipText(this, choice.name)
    }
  }
}
