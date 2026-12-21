package com.roy.android.reader.modules.transfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import kotlinx.coroutines.CoroutineScope

internal class TransferAdapter(
  scope: CoroutineScope,
  click: (Row, Boolean) -> Unit,
  private val image: () -> Bitmap?
) : RowAdapter(scope, click) {
  override fun getItemViewType(position: Int) = if (TransferRowKeys.QR == item(position).key) { QR } else { super.getItemViewType(position) }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    if (QR != viewType) {
      return super.onCreateViewHolder(parent, viewType)
    }
    return Holder(InvitationView(parent.context))
  }

  override fun bind(holder: Holder, row: Row) {
    val view = holder.itemView
    if (view is InvitationView) {
      view.image = image()
    } else {
      super.bind(holder, row)
    }
  }

  override fun onViewRecycled(holder: Holder) {
    (holder.itemView as? InvitationView)?.image = null
    super.onViewRecycled(holder)
  }

  private class InvitationView(context: Context, attrs: AttributeSet?, style: Int, res: Int) : View(context, attrs, style, res) {
    constructor(context: Context, attrs: AttributeSet?, style: Int) : this(context, attrs, style, 0)
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
    constructor(context: Context) : this(context, null)

    private val bounds = Rect()
    private val paint = Paint().apply { this.isFilterBitmap = false }
    var image: Bitmap? = null
      set(value) {
        field = value
        invalidate()
      }

    init {
      id = R.id.direct_qr
      contentDescription = context.getString(R.string.direct_qr)
      layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 256.dpi)
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val bitmap = image ?: return
      // Integer scaling keeps every module sharp, including the white quiet zone on dark themes.
      val scale = minOf(width - 32.dpi, height) / bitmap.width
      val side = bitmap.width * scale.coerceAtLeast(1)
      val x = (width - side) / 2
      val y = (height - side) / 2
      bounds.set(x, y, x + side, y + side)
      canvas.drawBitmap(bitmap, null, bounds, paint)
    }
  }

  private companion object {
    const val QR = 1
  }
}
