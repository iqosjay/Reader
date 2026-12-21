package com.roy.android.reader.modules.statistics

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.cardAction
import com.roy.android.reader.modules.library.cardIllustration
import com.roy.android.reader.modules.library.rowRipple
import com.roy.android.reader.modules.library.rowText

internal class StatisticsRowView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val eyebrow = context.rowText(R.id.eyebrow, 12).apply { this.letterSpacing = .14f }
  val headline = context.rowText(R.id.headline, 24, bold = true, lines = 2)
  val action = context.cardAction()

  init {
    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
      this.marginStart = 16.dpi
      this.marginEnd = 16.dpi
      this.topMargin = 8.dpi
      this.bottomMargin = 12.dpi
    }
    minimumHeight = 180.dpi
    elevation = 2.dpf
    foreground = context.rowRipple()
    isFocusable = true
    addView(context.cardIllustration(R.drawable.hills), MATCH_PARENT, MATCH_PARENT)
    val body = LinearLayout(context).apply {
      this.orientation = LinearLayout.VERTICAL
      val inset = 24.dpi
      this.setPadding(inset, inset, inset, inset)
      this.addView(eyebrow, WRAP_CONTENT, WRAP_CONTENT)
      this.addView(headline, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        this.marginEnd = 40.dpi
        this.topMargin = 8.dpi
      })
      this.addView(action, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        this.topMargin = 24.dpi
      })
    }
    addView(body, MATCH_PARENT, WRAP_CONTENT)
  }
}
