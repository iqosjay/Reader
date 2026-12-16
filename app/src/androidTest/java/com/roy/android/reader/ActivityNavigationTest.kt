package com.roy.android.reader

import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.modules.main.MainActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityNavigationTest {
  @Test
  fun settingsReturnsToShelf() {
    ActivityScenario.launch(MainActivity::class.java).use {
      onView(withId(R.id.settings)).perform(click())
      onView(withText(R.string.settings)).check(matches(isDisplayed()))
      pressBack()
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun recreateSettings() {
    ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
      scenario.recreate()
      onView(withText(R.string.settings)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun restoreSearchThenClearAndClose() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      onView(withId(R.id.search)).perform(click())
      onView(withId(CommonR.id.clear)).perform(awaitVisibility(true))
      onView(withId(CommonR.id.query)).perform(replaceText("Reader"))
      closeSoftKeyboard()
      scenario.recreate()
      onView(withId(CommonR.id.query)).check(matches(withText("Reader")))
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).check(matches(withText(""))).check(matches(isDisplayed()))
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun importActionsCollapseAndOpenLocalImport() {
    ActivityScenario.launch(MainActivity::class.java).use {
      onView(withId(R.id.menu_fab)).perform(click())
      onView(withId(R.id.menu_network)).perform(awaitVisibility(true), click())
      onView(withId(R.id.menu_actions)).perform(awaitVisibility(false))
      onView(withId(R.id.menu_fab)).perform(click())
      onView(withId(R.id.menu_device)).perform(awaitVisibility(true), click())
      onView(withText(R.string.import_books)).check(matches(isDisplayed()))
      pressBack()
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  // Reveal and FAB animations can be disabled or scaled by the device.
  private fun awaitVisibility(shown: Boolean) = object : ViewAction {
    override fun getConstraints() = isAssignableFrom(View::class.java)
    override fun getDescription() = "Wait for the animation to finish"

    override fun perform(controller: UiController, view: View) {
      val deadline = SystemClock.uptimeMillis() + 5000L
      while (view.isShown != shown || (shown && (1f != view.alpha || 1f != view.scaleX))) {
        if (SystemClock.uptimeMillis() >= deadline) {
          throw AssertionError("Unexpected visibility for view " + view.id)
        }
        controller.loopMainThreadForAtLeast(16L)
      }
    }
  }
}
