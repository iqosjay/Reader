package com.roy.android.reader.reader

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings

object ReaderMotion {
  const val MODE_DURATION = 180L

  fun enabled(context: Context): Boolean {
    if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
      return ValueAnimator.areAnimatorsEnabled()
    }
    return 0f < Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
  }
}
