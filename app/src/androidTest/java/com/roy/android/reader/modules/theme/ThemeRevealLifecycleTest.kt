package com.roy.android.reader.modules.theme

import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.R
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.launchPage
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.repo
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeRevealLifecycleTest {
  @Test
  fun modeChangesReuseTheHostAndFinishWithOneScaledCheck() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val repo = instrumentation.targetContext.repo
    runBlocking { withTimeout(5.seconds) { repo.ready.first { it } } }
    val original = repo.options.value
    try {
      instrumentation.runOnMainSync {
        repo.configure(original.withDefaultTheme().change(PreferenceKeys.E_INK, false))
      }
      launchPage(ThemeActivity()).use { scenario ->
        lateinit var originalHost: LauncherActivity
        scenario.onActivity { originalHost = it }
        fun await(mode: AppearanceMode) {
          val deadline = SystemClock.elapsedRealtime() + 5000L
          do {
            var ready = false
            scenario.onActivity { host ->
              assertSame(originalHost, host)
              val group = host.findViewById<ModeButtons>(R.id.theme_modes) ?: return@onActivity
              val colors = host.appearance.value
              val actual = com.google.android.material.color.MaterialColors.getColor(host, androidx.appcompat.R.attr.colorPrimary, "Reader")
              val touch = android.util.TypedValue()
              assertTrue(host.theme.resolveAttribute(androidx.appcompat.R.attr.selectableItemBackgroundBorderless, touch, true))
              ready = actual == colors.primary && mode == repo.options.value.appearanceMode && AppearanceMode.entries.all { choice ->
                val button = group.getChildAt(choice.ordinal) as ModeButton
                val checked = choice == mode
                val fraction = if (checked) { 1f } else { 0f }
                button.isChecked == checked && fraction == button.fraction
              }
            }
            if (ready) {
              scenario.onActivity { host ->
                val slot = requireNotNull(host.current?.barSlot)
                val bar = host.findViewById<View>(R.id.bar)
                assertSame(slot, bar.parent)
                assertEquals(host.appearance.value.brand, (slot.background as ColorDrawable).color)
                assertEquals(host.appearance.value.brand, (bar.background as ColorDrawable).color)
                assertEquals(slot.bottom, host.findViewById<View>(R.id.theme_palette).top)
              }
              return
            }
            SystemClock.sleep(16L)
          } while (SystemClock.elapsedRealtime() < deadline)
          error("Mode failed to settle at $mode")
        }
        await(AppearanceMode.FOLLOW_SYSTEM)
        for (choice in listOf(AppearanceMode.LIGHT, AppearanceMode.DARK, AppearanceMode.LIGHT, AppearanceMode.FOLLOW_SYSTEM)) {
          scenario.onActivity { host ->
            val group = requireNotNull(host.findViewById<ModeButtons>(R.id.theme_modes))
            assertEquals(3, group.childCount)
            assertTrue(group.getChildAt(choice.ordinal).performClick())
          }
          await(choice)
        }
      }
    } finally {
      instrumentation.runOnMainSync { repo.configure(original) }
    }
  }
}
