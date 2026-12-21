package com.roy.android.reader.modules.reading

import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.view.View
import com.roy.android.reader.modules.settings.EYE_CARE_TINT
import com.roy.android.reader.reader.ReaderView

/** Both panel containers share the reader's window origin, including the system bars. */
internal class PanelPaperDrawable(
  private val reader: ReaderView,
  private val panel: View,
  paper: Int,
  private val warm: Boolean
) : ColorDrawable(paper) {
  override fun draw(canvas: Canvas) {
    canvas.let { surface ->
      surface.save()
      surface.clipRect(bounds)
      super.draw(surface)
      // Cancel the panel offset, including its slide, without allocating a cropped bitmap.
      surface.translate(-panel.x, -panel.y)
      reader.drawPaperTexture(surface)
      if (warm) {
        surface.drawColor(EYE_CARE_TINT)
      }
      surface.restore()
    }
  }
}
