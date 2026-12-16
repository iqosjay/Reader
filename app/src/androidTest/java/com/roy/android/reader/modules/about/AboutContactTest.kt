package com.roy.android.reader.modules.about

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.intent.IntentStubberRegistry
import com.roy.android.reader.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutContactTest {
  @Test
  fun opensMailWithRecipientAndRepositoryInBrowser() {
    val address = "iqosjay@gmail.com"
    val repositoryURL = "https://github.com/iqosjay/Reader"
    val requests = mutableListOf<Intent>()
    ActivityScenario.launch(AboutActivity::class.java).use {
      // Capture the outgoing intents without opening another app or requiring a configured account.
      IntentStubberRegistry.load { intent ->
        requests.add(Intent(intent))
        Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
      }
      try {
        onView(withId(R.id.about_email)).check(matches(withText(address))).perform(scrollTo(), click())
        onView(withId(R.id.about_github)).check(matches(withText(repositoryURL))).perform(scrollTo(), click())
      } finally {
        IntentStubberRegistry.reset()
      }
    }
    assertEquals(2, requests.size)
    requests.first().let {
      assertEquals(Intent.ACTION_SENDTO, it.action)
      assertEquals("mailto:$address", it.dataString)
      assertEquals(listOf(address), it.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList())
    }
    requests.last().let {
      assertEquals(Intent.ACTION_VIEW, it.action)
      assertEquals(repositoryURL, it.dataString)
      assertTrue(it.hasCategory(Intent.CATEGORY_BROWSABLE))
      assertEquals("https:", it.selector?.dataString)
    }
  }
}
