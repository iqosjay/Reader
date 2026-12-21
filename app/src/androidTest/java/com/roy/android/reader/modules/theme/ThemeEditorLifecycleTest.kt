package com.roy.android.reader.modules.theme

import android.graphics.Color
import android.view.ViewGroup
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.roy.android.reader.R
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.launchPage
import com.roy.android.reader.repo
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeEditorLifecycleTest {
  private fun ViewGroup.button(label: Int) = descendants.filterIsInstance<MaterialButton>().single { it.text == context.getString(label) }
  private fun ViewGroup.hex() = descendants.filterIsInstance<ThemeColorPicker>().single().descendants.filterIsInstance<TextInputEditText>().single()

  @Test
  fun draftSurvivesRecreationAndSavesOnlyOnExplicitApply() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val repo = instrumentation.targetContext.repo
    runBlocking { withTimeout(5.seconds) { repo.ready.first { it } } }
    val original = repo.options.value
    try {
      launchPage(ThemeEditorActivity()).use { scenario ->
        scenario.onActivity { host ->
          val editor = checkNotNull(host.current).pageRoot as ViewGroup
          editor.hex().setText("#247D98")
          editor.button(R.string.theme_accent).performClick()
          editor.hex().setText("#CC")
          assertFalse(editor.button(R.string.theme_save).isEnabled)
          assertEquals(original, repo.options.value)
        }
        scenario.recreate()
        scenario.onActivity { host ->
          val editor = checkNotNull(host.current).pageRoot as ViewGroup
          assertEquals("#CC", editor.hex().text.toString())
          assertFalse(editor.button(R.string.theme_save).isEnabled)
          editor.hex().setText("#CC2255")
          assertEquals(original, repo.options.value)
          val save = editor.button(R.string.theme_save)
          assertTrue(save.isEnabled)
          save.performClick()
          val saved = repo.options.value
          val choice = saved.savedThemes().single { it.id == saved.text(PreferenceKeys.THEME_ID) }
          assertEquals(Color.rgb(36, 125, 152), choice.primary)
          assertEquals(Color.rgb(204, 34, 85), requireNotNull(choice.accent))
          assertEquals(original.appearanceMode, saved.appearanceMode)
        }
      }
    } finally {
      instrumentation.runOnMainSync { repo.configure(original) }
    }
  }
}
