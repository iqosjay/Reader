package com.roy.android.reader.modules.main

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Line
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.R as Material
import com.roy.android.reader.R
import com.roy.android.reader.common.BaseListAdapter
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.modules.library.rowIcon
import com.roy.android.reader.modules.library.rowRipple
import com.roy.android.reader.modules.library.rowText
import com.roy.android.reader.theme.Palette

internal enum class DrawerItem(
  @param:IdRes val viewId: Int,
  @param:StringRes val label: Int,
  @param:StringRes val icon: Int = 0,
  val divider: Boolean = false
) {
  HEADER(View.NO_ID, R.string.app_name),
  THEME(R.id.drawer_theme, R.string.theme, R.string.icon_theme),
  READING(R.id.drawer_reading, R.string.reading_settings, R.string.icon_type),
  WIFI(R.id.drawer_wifi, R.string.wifi_title, R.string.icon_wifi, true),
  ARCHIVE(R.id.drawer_archive, R.string.archived, R.string.icon_archive),
  SETTINGS(R.id.drawer_settings, R.string.settings, R.string.icon_settings, true),
  ABOUT(R.id.drawer_about, R.string.about, R.string.icon_about),
  LICENSES(R.id.drawer_licenses, R.string.licenses)
}

internal class ShelfDrawerAdapter(private var colors: Palette) : BaseListAdapter<DrawerItem, ShelfDrawerAdapter.Holder>() {
  var onSelect: ((Int) -> Unit)? = null

  class Holder(view: View) : RecyclerView.ViewHolder(view)

  private var stats = DrawerStats()

  init {
    updateItems(DrawerItem.entries)
  }

  fun showStats(value: DrawerStats) {
    val previous = stats
    stats = value
    if (previous.minutes != value.minutes || previous.books != value.books) {
      notifyItemChanged(DrawerItem.HEADER.ordinal)
    }
    if (previous.archived != value.archived) {
      notifyItemChanged(DrawerItem.ARCHIVE.ordinal)
    }
  }

  fun paint(palette: Palette) {
    colors = palette
    notifyItemRangeChanged(0, itemCount)
  }

  override fun key(data: DrawerItem) = data.name

  override fun getItemViewType(position: Int) = if (DrawerItem.HEADER == item(position)) { HEADER } else { ACTION }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    val view = if (HEADER == viewType) {
      Header(parent.context).apply {
        this.today.setClickAction { onSelect?.invoke(R.id.drawer_today) }
        this.books.setClickAction { onSelect?.invoke(R.id.drawer_books) }
      }
    } else {
      Action(parent.context)
    }
    view.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    return Holder(view)
  }

  override fun onBindViewHolder(holder: Holder, position: Int) {
    when (val view = holder.itemView) {
      is Header -> view.bind(colors, stats)
      is Action -> {
        val item = item(position)
        view.let {
          it.bind(item, colors, stats.archived)
          it.button.setClickAction(item.name) { onSelect?.invoke(item.viewId) }
        }
      }
    }
  }

  private class Header(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val mountains = ImageView(context).apply {
      this.scaleType = ImageView.ScaleType.FIT_XY
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      this.setImageResource(R.drawable.ink_mountains)
    }
    private val name = context.rowText(NO_ID, 22, compact = true).apply {
      this.setTextAppearance(Material.style.TextAppearance_Material3_TitleLarge)
      this.setText(R.string.app_name)
    }
    val today = Metric(context).apply {
      this.id = R.id.drawer_today
      this.value.id = R.id.drawer_minutes
      this.label.setText(R.string.today)
    }
    val books = Metric(context).apply {
      this.id = R.id.drawer_books
      this.value.id = R.id.drawer_book_count
      this.label.setText(R.string.drawer_books_label)
    }

    init {
      minimumHeight = 176.dpi
      addView(mountains, MATCH_PARENT, MATCH_PARENT)
      val logo = ImageView(context).apply {
        this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        this.setImageResource(R.drawable.reader_icon)
      }
      val metrics = LinearLayout(context).apply {
        this.orientation = LinearLayout.HORIZONTAL
        this.isBaselineAligned = false
        this.addView(today, Line(0, MATCH_PARENT, 1f))
        this.addView(books, Line(0, MATCH_PARENT, 1f))
      }
      val content = LinearLayout(context).apply {
        this.orientation = LinearLayout.VERTICAL
        this.setPaddingRelative(20.dpi, 16.dpi, 20.dpi, 12.dpi)
        this.addView(logo, Line(48.dpi, 48.dpi).apply { this.marginStart = 8.dpi })
        this.addView(name, Line(WRAP_CONTENT, WRAP_CONTENT).apply {
          this.marginStart = 8.dpi
          this.topMargin = 12.dpi
        })
        this.addView(metrics, Line(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
      }
      addView(content, MATCH_PARENT, WRAP_CONTENT)
    }

    fun bind(colors: Palette, stats: DrawerStats) {
      setBackgroundColor(colors.secondaryContainer)
      mountains.let {
        it.isVisible = !colors.eink
        it.setColorFilter(colors.onSecondaryContainer)
        it.alpha = .68f
      }
      name.setTextColor(colors.onSecondaryContainer)
      today.bind(colors, resources.getString(R.string.unit_minutes, stats.minutes))
      books.bind(colors, resources.getString(R.string.drawer_book_count, stats.books))
    }
  }

  private class Metric(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val label = context.rowText(NO_ID, 12, compact = true)
    val value = context.rowText(NO_ID, 22, compact = true)

    init {
      orientation = VERTICAL
      minimumHeight = 48.dpi
      gravity = Gravity.CENTER_VERTICAL
      background = context.rowRipple()
      isFocusable = true
      setPaddingRelative(8.dpi, 4.dpi, 8.dpi, 4.dpi)
      addView(label, MATCH_PARENT, WRAP_CONTENT)
      addView(value, MATCH_PARENT, WRAP_CONTENT)
    }

    fun bind(colors: Palette, amount: String) {
      label.setTextColor(colors.onSecondaryContainer)
      value.let {
        it.setTextColor(colors.onSecondaryContainer)
        it.text = amount
      }
    }
  }

  private class Action(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val divider = View(context)
    private val icon = context.rowIcon(NO_ID).apply {
      this.includeFontPadding = false
      this.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24.dpf)
    }
    private val label = context.rowText(NO_ID, 14).apply {
      this.setTextAppearance(Material.style.TextAppearance_Material3_LabelLarge)
    }
    private val count = context.rowText(NO_ID, 14)
    val button = LinearLayout(context).apply {
      this.orientation = HORIZONTAL
      this.gravity = Gravity.CENTER_VERTICAL
      this.minimumHeight = 56.dpi
      this.isFocusable = true
      this.setPaddingRelative(28.dpi, 8.dpi, 28.dpi, 8.dpi)
      this.addView(icon, Line(24.dpi, 24.dpi).apply { this.marginEnd = 12.dpi })
      this.addView(label, Line(0, WRAP_CONTENT, 1f))
      this.addView(count, Line(WRAP_CONTENT, WRAP_CONTENT).apply { this.marginStart = 12.dpi })
    }

    init {
      orientation = VERTICAL
      addView(divider, Line(MATCH_PARENT, 1.dpi).apply {
        this.setMargins(28.dpi, 8.dpi, 28.dpi, 8.dpi)
      })
      addView(button, MATCH_PARENT, WRAP_CONTENT)
    }

    fun bind(item: DrawerItem, colors: Palette, archived: Int) {
      divider.let {
        it.isVisible = item.divider
        it.setBackgroundColor(colors.outlineVariant)
      }
      val mask = GradientDrawable().apply {
        this.cornerRadius = 28.dpf
        this.setColor(Color.WHITE)
      }
      button.let {
        it.id = item.viewId
        val ripple = ColorStateList.valueOf(ColorUtils.setAlphaComponent(colors.text, 31))
        it.background = RippleDrawable(ripple, null, InsetDrawable(mask, 12.dpi, 0, 12.dpi, 0))
      }
      icon.let {
        if (DrawerItem.LICENSES == item) {
          val license = context.getDrawable(R.drawable.ic_open_source_licenses)?.mutate()
          license?.setTint(colors.actionIcon)
          it.text = null
          it.setCompoundDrawablesWithIntrinsicBounds(license, null, null, null)
        } else {
          it.setCompoundDrawables(null, null, null, null)
          it.setTextColor(colors.actionIcon)
          it.setText(item.icon)
        }
      }
      label.let {
        it.setText(item.label)
        it.setTextColor(colors.text)
      }
      count.let {
        it.id = if (DrawerItem.ARCHIVE == item) { R.id.drawer_archive_count } else { NO_ID }
        it.isVisible = DrawerItem.ARCHIVE == item && 0 < archived
        it.setTextColor(colors.muted)
        it.text = if (it.isVisible) { archived.toString() } else { null }
      }
    }
  }

  private companion object {
    const val HEADER = 0
    const val ACTION = 1
  }
}
