package com.roy.android.reader.modules.library

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.view.isVisible
import com.google.android.material.R as Material
import com.roy.android.reader.R
import com.roy.android.reader.base.drawActionbarShadow
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils.setClickAction
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.theme.Palette

class ListContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : LinearLayout(context, attrs, style, res) {
  constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  val barSlot = FrameLayout(context)
  private val body = FrameLayout(context)
  private var listAccessibility = IMPORTANT_FOR_ACCESSIBILITY_AUTO
  internal var loadingView: LoadingView? = null
    private set
  val list = RecyclerListView(context).apply {
    this.id = R.id.list
    this.clipToPadding = false
    this.isEmptyViewEnabled = false
    this.setPadding(0, 0, 0, 16.dpi)
    this.setBackgroundColor(context.getColor(R.color.paper))
  }
  val job = LinearLayout(context).apply {
    this.id = R.id.job
    this.orientation = VERTICAL
    this.gravity = Gravity.BOTTOM
    this.visibility = GONE
  }
  val status = context.rowText(R.id.status, 14).apply {
    this.maxLines = 2
    this.setTextAppearance(Material.style.TextAppearance_Material3_BodyMedium)
    val inset = 8.dpi
    this.setPadding(inset, inset, inset, inset)
  }
  val cancel = context.rowText(R.id.cancel, 14).apply {
    this.minWidth = 64.dpi
    this.gravity = Gravity.CENTER
    this.background = context.rowRipple()
    this.setText(R.string.cancel)
    this.setTextAppearance(Material.style.TextAppearance_Material3_LabelLarge)
    this.setPaddingRelative(8.dpi, 0, 8.dpi, 0)
  }
  val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
    this.id = R.id.progress
  }

  init {
    orientation = VERTICAL
    addView(barSlot, MATCH_PARENT, 64.dpi)
    body.addView(list, MATCH_PARENT, MATCH_PARENT)
    addView(body, LayoutParams(MATCH_PARENT, 0, 1f))
    val controls = LinearLayout(context).apply {
      this.gravity = Gravity.CENTER_VERTICAL
      this.setPaddingRelative(16.dpi, 0, 16.dpi, 0)
      this.addView(status, LayoutParams(0, WRAP_CONTENT, 1f))
      this.addView(cancel, WRAP_CONTENT, 48.dpi)
    }
    job.run {
      addView(controls, MATCH_PARENT, WRAP_CONTENT)
      addView(progress, MATCH_PARENT, 4.dpi)
    }
    addView(job, MATCH_PARENT, WRAP_CONTENT)
  }

  override fun dispatchDraw(canvas: Canvas) {
    super.dispatchDraw(canvas)
    canvas.drawActionbarShadow(barSlot)
  }

  internal fun paint(colors: Palette) {
    job.let {
      it.elevation = if (colors.eink) { 0f } else { 3.dpf }
      it.setBackgroundColor(colors.containerHigh)
    }
    status.setTextColor(colors.text)
    cancel.setTextColor(colors.primary)
    progress.let {
      val tint = ColorStateList.valueOf(colors.primary)
      it.progressTintList = tint
      it.indeterminateTintList = tint
      it.progressBackgroundTintList = ColorStateList.valueOf(colors.outlineVariant)
    }
    loadingView?.takeIf { it.isVisible }?.paint(colors)
  }

  internal fun startLoading(colors: Palette, onCancel: View.OnClickListener): LoadingView {
    val view = loadingView ?: LoadingView(context).also {
      it.isVisible = false
      body.addView(it, MATCH_PARENT, MATCH_PARENT)
      loadingView = it
    }
    if (!view.isVisible) {
      // Keep the shared bar and drawer accessible while the overlay covers the list.
      listAccessibility = list.importantForAccessibility
      list.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      view.run {
        scrollTo(0, 0)
        cancel.setClickAction(onCancel)
        paint(colors)
        isVisible = true
      }
    }
    return view
  }

  internal fun stopLoading() {
    val view = loadingView ?: return
    if (view.isVisible) {
      view.isVisible = false
      list.importantForAccessibility = listAccessibility
    }
  }
}
