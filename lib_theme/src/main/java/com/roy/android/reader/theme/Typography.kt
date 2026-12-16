package com.roy.android.reader.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.res.ResourcesCompat

object Typography {
  @Volatile private var regular: Typeface? = null

  fun regular(context: Context): Typeface {
    regular?.let { return it }
    val typeface = if (29 <= Build.VERSION.SDK_INT) {
      combined(context)
    } else {
      ResourcesCompat.getFont(context, R.font.noto_sc) ?: Typeface.DEFAULT
    }
    regular = typeface
    return typeface
  }

  @RequiresApi(29)
  private fun combined(context: Context): Typeface {
    val latin = FontFamily.Builder(Font.Builder(context.resources, R.font.roboto).build()).build()
    val chinese = FontFamily.Builder(Font.Builder(context.resources, R.font.noto_sc).build()).build()
    return Typeface.CustomFallbackBuilder(latin).addCustomFallback(chinese).build()
  }
}
