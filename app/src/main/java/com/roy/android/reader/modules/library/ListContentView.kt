package com.roy.android.reader.modules.library

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.common.widgets.RecyclerListView

class ListContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val bar = Actionbar(context).apply { this.id = R.id.bar }
  val list = RecyclerListView(context).apply {
    this.id = R.id.list
    this.clipToPadding = false
    this.isEmptyViewEnabled = false
    setPadding(0, 0, 0, 16.dpi)
    setBackgroundColor(context.getColor(R.color.paper))
  }
  val job = LinearLayout(context).apply {
    this.id = R.id.job
    this.orientation = VERTICAL
    this.elevation = 12.dpf
    this.gravity = Gravity.BOTTOM
    this.visibility = GONE
    setBackgroundColor(0xff263832.toInt())
  }
  val status = context.rowText(R.id.status, 14).apply {
    this.maxLines = 2
    setTextColor(Color.WHITE)
    val inset = 8.dpi
    setPadding(inset, inset, inset, inset)
  }
  val cancel = context.rowText(R.id.cancel, 14).apply {
    this.minWidth = 64.dpi
    this.gravity = Gravity.CENTER
    this.background = context.rowRipple()
    setText(R.string.cancel)
    setTextColor(0xffffda78.toInt())
    setPaddingRelative(8.dpi, 0, 8.dpi, 0)
  }
  val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
    this.id = R.id.progress
    this.progressTintList = ColorStateList.valueOf(0xffffda78.toInt())
  }

  init {
    orientation = VERTICAL
    addView(bar, MATCH_PARENT, 56.dpi)
    addView(list, LayoutParams(MATCH_PARENT, 0, 1f))
    val controls = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      setPaddingRelative(16.dpi, 0, 16.dpi, 0)
      addView(status, LayoutParams(0, WRAP_CONTENT, 1f))
      addView(cancel, WRAP_CONTENT, 48.dpi)
    }
    job.run {
      addView(controls, MATCH_PARENT, WRAP_CONTENT)
      addView(progress, MATCH_PARENT, 4.dpi)
    }
    addView(job, MATCH_PARENT, WRAP_CONTENT)
  }
}
