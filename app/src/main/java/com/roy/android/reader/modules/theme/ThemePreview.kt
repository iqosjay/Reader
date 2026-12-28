package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.google.android.material.R as Material
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.cardIllustration
import com.roy.android.reader.modules.library.round
import com.roy.android.reader.modules.library.rowText

internal class ThemePreview(context: Context, attrs: AttributeSet?, style: Int, res: Int) : PreviewLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val palette = (context as ReaderTheme).appearance.palette(context)

  init {
    orientation = VERTICAL
    round(palette.surface, 20)
    foreground = GradientDrawable().apply {
      this.setColor(Color.TRANSPARENT)
      this.cornerRadius = 20.dpf
      this.setStroke(1.dpi, palette.outlineVariant)
    }
    val inset = 12.dpi
    addView(recentBook(), LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
      this.setMargins(inset, inset, inset, 0)
    })
    addView(ImageView(context).apply {
      this.scaleType = ImageView.ScaleType.CENTER
      this.setImageResource(R.drawable.ic_add)
      this.setColorFilter(if (palette.eink) { palette.onPrimary } else { palette.onPrimaryContainer })
      this.round(if (palette.eink) { palette.primary } else { palette.primaryContainer }, 12)
      this.elevation = if (palette.eink) { 0f } else { 4.dpf }
      this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LayoutParams(40.dpi, 40.dpi).apply {
      this.gravity = Gravity.END
      this.setMargins(inset, inset, inset, inset)
    })
  }

  // Keep the sample independent of the library and its asynchronous cover loading.
  private fun recentBook() = FrameLayout(context).apply {
    this.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    this.round(palette.primaryContainer, 16)
    if (!palette.eink) {
      this.elevation = 1.dpf
      this.addView(context.cardIllustration(R.drawable.ink_mountains).apply {
        this.adjustViewBounds = true
        this.maxHeight = 120.dpi
        this.scaleType = ImageView.ScaleType.FIT_XY
        this.setColorFilter(palette.onPrimaryContainer)
        this.alpha = .64f
      }, MATCH_PARENT, MATCH_PARENT)
    }
    val body = PreviewLayout(context).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      this.clipToPadding = false
      this.setPadding(12.dpi, 12.dpi, 12.dpi, 12.dpi)
      this.addView(ImageView(context).apply {
        this.round(palette.tertiary, 4)
        this.scaleType = ImageView.ScaleType.CENTER
        this.setImageResource(R.drawable.ic_reading_preview)
        this.setColorFilter(palette.onTertiary)
        if (!palette.eink) {
          this.foreground = context.getDrawable(R.drawable.hills)
          this.elevation = 2.dpf
        }
      }, LayoutParams(64.dpi, 96.dpi).apply {
        this.marginEnd = 14.dpi
      })
      this.addView(bookLabels(), LayoutParams(0, WRAP_CONTENT, 1f))
    }
    this.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_VERTICAL))
  }

  private fun bookLabels() = LinearLayout(context).apply {
    this.orientation = VERTICAL
    this.addView(context.rowText(NO_ID, 12, compact = true).apply {
      this.setText(R.string.widget_title)
      this.setTextColor(palette.onPrimaryContainer)
    })
    this.addView(context.rowText(NO_ID, 16, lines = 2, compact = true).apply {
      this.setText(R.string.theme_sample_title)
      this.setTextAppearance(Material.style.TextAppearance_Material3_TitleMedium)
      this.setTextColor(palette.onPrimaryContainer)
    }, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 4.dpi })
    this.addView(context.rowText(NO_ID, 12, compact = true).apply {
      this.setText(R.string.theme_sample_chapter)
      this.setTextColor(palette.onPrimaryContainer)
    }, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { this.topMargin = 2.dpi })
    this.addView(context.rowText(NO_ID, 12).apply {
      this.setText(R.string.continue_action)
      this.setTextColor(palette.onPrimary)
      this.round(palette.primary, 24)
      this.setPadding(12.dpi, 5.dpi, 12.dpi, 5.dpi)
      this.gravity = Gravity.CENTER
    }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { this.topMargin = 8.dpi })
  }
}

// The reveal captures the old theme on a bitmap canvas, which skips elevation and clipToOutline.
internal open class PreviewLayout(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
    val surface = child.background
    if (canvas.isHardwareAccelerated || !child.clipToOutline || surface !is GradientDrawable) {
      return super.drawChild(canvas, child, drawingTime)
    }
    val radius = surface.cornerRadius
    val outline = Path().apply {
      this.addRoundRect(child.left.toFloat(), child.top.toFloat(), child.right.toFloat(), child.bottom.toFloat(), radius, radius, Path.Direction.CW)
    }
    val depth = child.elevation
    if (0f < depth) {
      val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = surface.color?.defaultColor ?: Color.TRANSPARENT
        this.setShadowLayer(depth, 0f, depth * .5f, 0x30000000)
      }
      canvas.drawPath(outline, shadow)
    }
    val saved = canvas.save()
    return try {
      canvas.clipPath(outline)
      super.drawChild(canvas, child, drawingTime)
    } finally {
      canvas.restoreToCount(saved)
    }
  }
}
