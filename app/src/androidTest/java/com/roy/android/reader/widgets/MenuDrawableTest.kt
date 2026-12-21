package com.roy.android.reader.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.widgets.MenuDrawable
import com.roy.android.reader.common.widgets.MenuDrawable.Icon
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuDrawableTest {
  @Test
  fun threeBarsBecomeAnArrowAndMirrorInRtl() {
    withIcon { drawable, image ->
      assertEquals(24.dpi, drawable.intrinsicWidth)
      assertEquals(24.dpi, drawable.intrinsicHeight)
      assertEquals(Icon.MENU, drawable.icon)
      drawable.iconColor = Color.BLUE
      image.render(drawable)
      for (y in listOf(36, 56, 76)) {
        assertEquals(Color.BLUE, image.getPixel(36, y))
        assertEquals(Color.BLUE, image.getPixel(84, y))
      }
      assertEquals(Color.TRANSPARENT, image.getPixel(60, 46))

      drawable.setIcon(Icon.BACK, animated = false)
      image.render(drawable)
      assertEquals(Color.BLUE, image.getPixel(60, 56))
      for (y in listOf(42, 70)) {
        assertEquals(Color.BLUE, image.getPixel(46, y))
        assertEquals(Color.TRANSPARENT, image.getPixel(74, y))
      }

      drawable.run {
        setLayoutDirection(View.LAYOUT_DIRECTION_RTL)
        setAlpha(128)
      }
      image.render(drawable)
      for (y in listOf(42, 70)) {
        assertEquals(Color.TRANSPARENT, image.getPixel(46, y))
        assertEquals(128, Color.alpha(image.getPixel(74, y)))
      }
    }
  }

  @Test
  fun interruptedAnimationSettlesOnTheLatestIcon() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      withIcon { drawable, image ->
        drawable.run {
          setIcon(Icon.BACK)
          setIcon(Icon.MENU)
          jumpToCurrentState()
        }
        assertEquals(Icon.MENU, drawable.icon)
        image.render(drawable)
        assertEquals(Color.BLACK, image.getPixel(84, 36))

        drawable.run {
          setIcon(Icon.BACK)
          setVisible(false, false)
          setVisible(true, false)
        }
        assertEquals(Icon.BACK, drawable.icon)
        image.render(drawable)
        assertEquals(Color.TRANSPARENT, image.getPixel(84, 36))
        assertEquals(Color.BLACK, image.getPixel(46, 42))
      }
    }
  }

  private fun withIcon(block: (MenuDrawable, Bitmap) -> Unit) {
    // Offset, non-square bounds give a 4x viewport centered at (60, 56) at any screen density.
    val drawable = MenuDrawable().apply {
      this.setBounds(4, 8, 116, 104)
    }
    val image = Bitmap.createBitmap(120, 112, Bitmap.Config.ARGB_8888)
    try {
      block(drawable, image)
    } finally {
      drawable.jumpToCurrentState()
      image.recycle()
    }
  }

  private fun Bitmap.render(drawable: MenuDrawable) {
    eraseColor(Color.TRANSPARENT)
    drawable.draw(Canvas(this))
  }
}
