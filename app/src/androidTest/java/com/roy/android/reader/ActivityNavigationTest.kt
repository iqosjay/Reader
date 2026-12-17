package com.roy.android.reader

import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.common.util.ViewUtils
import com.roy.android.reader.modules.main.MainActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.palette
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityNavigationTest {
  @Test
  fun settingsReturnsToShelf() {
    ActivityScenario.launch(MainActivity::class.java).use {
      openActionBarOverflowOrOptionsMenu(InstrumentationRegistry.getInstrumentation().targetContext)
      onView(withText(R.string.settings)).perform(click())
      onView(withText(R.string.settings)).check(matches(isDisplayed()))
      pressBack()
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun aboutShowsInstalledVersionAndOpensLicenses() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    @Suppress("DEPRECATION")
    val version = requireNotNull(context.packageManager.getPackageInfo(context.packageName, 0).versionName)
    ActivityScenario.launch(MainActivity::class.java).use {
      openActionBarOverflowOrOptionsMenu(context)
      onView(withText(R.string.about)).perform(click())
      onView(withId(R.id.about_icon)).check(matches(isDisplayed()))
      onView(withId(R.id.about_version)).check(matches(withSubstring(version)))
      onView(withId(R.id.about_licenses)).perform(scrollTo(), click())
      onView(withId(R.id.list)).check(matches(isDisplayed()))
      onView(withText(R.string.licenses)).check(matches(isDisplayed()))
      pressBack()
      onView(withId(R.id.about_name)).perform(scrollTo()).check(matches(withText(R.string.app_name)))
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
      onView(withId(CommonR.id.search_layer)).perform(awaitSearchPrimary())
      onView(withId(CommonR.id.query)).perform(replaceText("Reader"))
      closeSoftKeyboard()
      scenario.recreate()
      onView(withId(CommonR.id.search_layer)).perform(awaitSearchPrimary())
      onView(withId(CommonR.id.query)).check(matches(withText("Reader")))
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).check(matches(withText(""))).check(matches(isDisplayed()))
      onView(withId(CommonR.id.clear)).perform(awaitClickInterval(), click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun mainFabCanReverseBeforeTheDefaultClickInterval() {
    ActivityScenario.launch(MainActivity::class.java).use {
      // Separate Espresso clicks can wait for the entire animation between taps.
      onView(withId(R.id.menu_fab)).perform(object : ViewAction {
        override fun getConstraints() = isDisplayed()
        override fun getDescription() = "Reverse the import menu on the next frame"

        override fun perform(controller: UiController, view: View) = view.run {
          performClick()
          assertEquals(resources.getString(R.string.close_menu), contentDescription)
          controller.loopMainThreadForAtLeast(16L)
          performClick()
          assertEquals(resources.getString(R.string.open_menu), contentDescription)
        }
      })
      onView(withId(R.id.menu_actions)).perform(awaitVisibility(false))
      onView(withId(R.id.menu_scrim)).perform(awaitVisibility(false))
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

  private fun awaitSearchPrimary() = object : ViewAction {
    override fun getConstraints() = isDisplayed()
    override fun getDescription() = "Wait for the search background to return to the primary color"

    override fun perform(controller: UiController, view: View) {
      val context = view.context
      val primary = context.repo.options.value.palette(context).brand
      val deadline = SystemClock.uptimeMillis() + 5000L
      while ((view.background as? ColorDrawable)?.color != primary) {
        if (SystemClock.uptimeMillis() >= deadline) {
          throw AssertionError("Search background did not return to the primary color")
        }
        controller.loopMainThreadForAtLeast(16L)
      }
    }
  }

  private fun awaitClickInterval() = object : ViewAction {
    override fun getConstraints() = isAssignableFrom(View::class.java)
    override fun getDescription() = "Wait for the next intentional click on the same button"

    override fun perform(controller: UiController, view: View) {
      controller.loopMainThreadForAtLeast(ViewUtils.CLICK_INTERVAL)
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
