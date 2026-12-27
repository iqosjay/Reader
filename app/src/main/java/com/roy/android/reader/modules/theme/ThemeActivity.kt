package com.roy.android.reader.modules.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.RecyclerListView
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.theme.Palette

class ThemeActivity : BaseActivity<ThemeContract.IView, ThemePresenter>(), ThemeContract.IView {
  private val content get() = contentView as ThemeContentView

  override fun createPresenter() = ThemePresenter()

  override fun onCreate() {
    super.onCreate()
    setContentView(ThemeContentView(context))
  }

  override fun onViewCreated(savedInstanceState: Bundle?) {
    useActionbar(content.barSlot, getString(R.string.theme))
  }

  override fun onPalette(colors: Palette) {
    val scheme = repo.options.value.appearance(host)
    content.let {
      it.barSlot.setBackgroundColor(colors.brand)
      it.list.let { list ->
        val scroll = list.layoutManager?.onSaveInstanceState()
        list.setBackgroundColor(colors.surface)
        list.adapter = ThemePaletteAdapter(presenter, scheme)
        if (null != scroll) {
          list.layoutManager?.onRestoreInstanceState(scroll)
        }
      }
    }
  }

  override fun changeTheme(source: View, next: Options) {
    if (!isResumed || isFinishing || !source.isAttachedToWindow) {
      return
    }
    val current = host.appearance.value
    val colors = next.palette(host)
    if (current === colors || !animationsEnabled()) {
      presenter.applyTheme(next)
      return
    }
    content.list.stopScroll()
    content.reveal.start(source, current, colors) { presenter.applyTheme(next) }
  }

  override fun onPause() {
    content.reveal.cancel()
    super.onPause()
  }

  override fun onViewDestroyed() {
    content.reveal.cancel()
    content.list.adapter = null
  }

  private class ThemeContentView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : FrameLayout(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    val barSlot = FrameLayout(context)
    val reveal = ThemeReveal(this)
    val list = RecyclerListView(context).apply {
      this.id = R.id.theme_palette
      this.layoutManager = LinearLayoutManager(context)
      this.itemAnimator = null
      this.clipToPadding = false
      this.isVerticalScrollBarEnabled = true
      this.isEmptyViewEnabled = false
      this.setPadding(16.dpi, 12.dpi, 16.dpi, 32.dpi)
      this.addOnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
        val inset = maxOf(16.dpi, (right - left - 560.dpi) / 2)
        if (inset != view.paddingLeft) {
          view.setPadding(inset, view.paddingTop, inset, view.paddingBottom)
        }
      }
    }

    init {
      clipToPadding = false
      addView(list, LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
        this.topMargin = 64.dpi
      })
      addView(barSlot, MATCH_PARENT, 64.dpi)
    }

    override fun dispatchDraw(canvas: Canvas) {
      super.dispatchDraw(canvas)
      if (canvas.isHardwareAccelerated || !barSlot.isShown || 0f >= barSlot.elevation) {
        return
      }
      // A bitmap canvas omits RenderNode shadows. Retain the elevated bar in the old theme snapshot.
      val top = barSlot.bottom.toFloat()
      val bottom = top + 2f * barSlot.elevation
      val shade = Paint().apply {
        this.shader = LinearGradient(
          0f, top, 0f, bottom, intArrayOf(0x25000000, 0x12000000, 0x07000000, 0),
          floatArrayOf(0f, .25f, .55f, 1f), Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, top, width.toFloat(), bottom, shade)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      reveal.cancel()
    }
  }
}
