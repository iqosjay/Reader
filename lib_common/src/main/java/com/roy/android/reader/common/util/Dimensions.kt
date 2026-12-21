package com.roy.android.reader.common.util

import android.content.res.Resources
import kotlin.math.roundToInt

object Dimensions {
  private val resources get() = Resources.getSystem()
  private val density: Float get() = resources.displayMetrics.density

  val Number.dpf: Float get() = this.toFloat() * density
  val Number.dpi: Int get() = this.dpf.roundToInt()
}
