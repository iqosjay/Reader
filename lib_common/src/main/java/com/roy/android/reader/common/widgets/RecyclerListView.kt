package com.roy.android.reader.common.widgets

import android.content.Context
import android.util.AttributeSet
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.common.R
import com.roy.android.reader.common.util.Dimensions.dpi

/** Draw the empty state inside the list without changing the parent or its scrolling behavior. */
open class RecyclerListView(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : RecyclerView(context, attrs, defStyleAttr) {
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, androidx.recyclerview.R.attr.recyclerViewStyle)
  constructor(context: Context) : this(context, null)

  var emptyView: EmptyView? = null
    set(value) {
      if (field !== value) {
        field?.visibility = GONE
        field = value
        removeInternalEmptyView()
      }
      updateEmptyView()
      requestLayout()
    }

  var isEmptyViewEnabled = true
    set(value) {
      if (field == value) {
        return
      }
      field = value
      updateEmptyView()
      requestLayout()
    }

  var emptyText: CharSequence = context.getText(R.string.common_empty_view_default)
    set(value) {
      if (field == value) {
        return
      }
      field = value
      internalEmptyView?.let {
        it.setText(value)
        layoutInternalEmptyView(it, width, height)
      }
    }

  var emptyHint: CharSequence = ""
    set(value) {
      if (field == value) {
        return
      }
      field = value
      internalEmptyView?.let {
        it.setHint(value)
        layoutInternalEmptyView(it, width, height)
      }
    }

  @get:DrawableRes
  var emptyIcon = R.drawable.ic_common_empty_list
    set(value) {
      if (field == value) {
        return
      }
      field = value
      internalEmptyView?.let {
        it.setImageResource(value)
        layoutInternalEmptyView(it, width, height)
      }
    }

  private var internalEmptyView: EmptyView? = null
  private var observedAdapter: Adapter<*>? = null
  private var emptyTextColor: Int? = null
  private var emptyIconTint: Int? = null

  private val adapterDataObserver = object : AdapterDataObserver() {
    override fun onChanged() = updateEmptyView()
    override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = updateEmptyView()
    override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) = updateEmptyView()
    override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = updateEmptyView()
    override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = updateEmptyView()
    override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = updateEmptyView()
  }

  init {
    val attributes = context.obtainStyledAttributes(attrs, R.styleable.RecyclerListView, defStyleAttr, 0)
    try {
      emptyIcon = attributes.getResourceId(R.styleable.RecyclerListView_empty_icon, emptyIcon)
      emptyText = attributes.getText(R.styleable.RecyclerListView_empty_text) ?: emptyText
      emptyHint = attributes.getText(R.styleable.RecyclerListView_empty_hint) ?: emptyHint
      if (attributes.hasValue(R.styleable.RecyclerListView_empty_icon_tint)) {
        emptyIconTint = attributes.getColor(R.styleable.RecyclerListView_empty_icon_tint, 0)
      }
      if (attributes.hasValue(R.styleable.RecyclerListView_empty_text_color)) {
        emptyTextColor = attributes.getColor(R.styleable.RecyclerListView_empty_text_color, 0)
      }
      isEmptyViewEnabled = attributes.getBoolean(R.styleable.RecyclerListView_empty_view_enabled, true)
    } finally {
      attributes.recycle()
    }
  }

  fun setEmptyColors(@ColorInt textColor: Int, @ColorInt iconTint: Int) {
    emptyTextColor = textColor
    emptyIconTint = iconTint
    internalEmptyView?.let { applyColors(it) }
  }

  private fun applyColors(view: EmptyView) {
    view.run {
      emptyTextColor?.let { this.setTextColor(it) }
      emptyIconTint?.let {
        this.setIconTint(it)
        this.setHintTextColor(it)
      }
    }
  }

  override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
    super.onInitializeAccessibilityNodeInfo(info)
    // Overlay children have no accessibility node in the regular view hierarchy.
    if (null == emptyView && shouldShowEmptyView() && info.contentDescription.isNullOrBlank()) {
      info.contentDescription = if (emptyHint.isBlank()) { emptyText } else { "$emptyText\n$emptyHint" }
    }
  }

  override fun setAdapter(adapter: Adapter<*>?) {
    unregisterAdapterObserver()
    super.setAdapter(adapter)
    registerAdapterObserver()
    updateEmptyView()
  }

  override fun swapAdapter(adapter: Adapter<*>?, removeAndRecycleExistingViews: Boolean) {
    unregisterAdapterObserver()
    super.swapAdapter(adapter, removeAndRecycleExistingViews)
    registerAdapterObserver()
    updateEmptyView()
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    registerAdapterObserver()
    updateEmptyView()
  }

  override fun onDetachedFromWindow() {
    unregisterAdapterObserver()
    emptyView?.visibility = GONE
    removeInternalEmptyView()
    super.onDetachedFromWindow()
  }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    val view = internalEmptyView
    if (null != view) {
      layoutInternalEmptyView(view, width, height)
    } else if (null == emptyView) {
      updateEmptyView()
    }
  }

  override fun onMeasure(widthSpec: Int, heightSpec: Int) {
    super.onMeasure(widthSpec, heightSpec)
    if (null == emptyView && shouldShowEmptyView() && MeasureSpec.EXACTLY != MeasureSpec.getMode(heightSpec)) {
      // A wrap_content list with no rows would otherwise collapse to zero height.
      val emptyHeight = 160.dpi
      setMeasuredDimension(measuredWidth, resolveSize(maxOf(measuredHeight, emptyHeight), heightSpec))
    }
  }

  private fun registerAdapterObserver() {
    if (null != observedAdapter || !isAttachedToWindow) {
      return
    }
    val current = adapter ?: return
    current.registerAdapterDataObserver(adapterDataObserver)
    observedAdapter = current
  }

  private fun unregisterAdapterObserver() {
    observedAdapter?.unregisterAdapterDataObserver(adapterDataObserver)
    observedAdapter = null
  }

  private fun shouldShowEmptyView(): Boolean = isEmptyViewEnabled && null != adapter && 0 == adapter?.itemCount

  private fun updateEmptyView() {
    if (!isAttachedToWindow || !shouldShowEmptyView()) {
      emptyView?.visibility = GONE
      internalEmptyView?.visibility = GONE
      return
    }
    // The overlay takes its initial bounds from the host, which can still be unmeasured on attach.
    if (null == emptyView && null == internalEmptyView && (0 == width || 0 == height)) {
      return
    }
    val target = emptyView ?: internalEmptyView ?: EmptyView(context).also {
      it.setText(emptyText)
      it.setHint(emptyHint)
      it.setImageResource(emptyIcon)
      applyColors(it)
      internalEmptyView = it
      overlay.add(it)
      layoutInternalEmptyView(it, width, height)
    }
    target.visibility = VISIBLE
  }

  private fun removeInternalEmptyView() {
    internalEmptyView?.let { overlay.remove(it) }
    internalEmptyView = null
  }

  private fun layoutInternalEmptyView(view: EmptyView, width: Int, height: Int) {
    view.let {
      it.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
      it.layout(0, 0, width, height)
    }
  }
}
