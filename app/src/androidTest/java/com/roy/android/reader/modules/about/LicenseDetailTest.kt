package com.roy.android.reader.modules.about

import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.repo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LicenseDetailTest {
  @Test
  fun eachComponentShowsTheLicenseNamedInItsNotice() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val rows = runBlocking { LicensesViewModel().rows(context.repo, Bundle()).first() }
    assertTrue(rows.isNotEmpty())
    assertEquals(context.assets.list("licenses").orEmpty().size, rows.size)
    assertEquals(rows.size, rows.distinctBy { it.title }.size)
    for (row in rows) {
      val file = row.key.substringAfter(':')
      val notice = context.assets.open("licenses/$file").bufferedReader().use { it.readText() }
        .replace(Regex("""\s+"""), " ").replace(" Version ", " ")
      assertTrue(row.detail.isNotBlank() && notice.contains(row.detail, ignoreCase = true))
      val intent = Intent(context, LicenseDetailActivity::class.java).putExtra(LicenseDetailActivity.EXTRA_FILE, file)
      ActivityScenario.launch<LicenseDetailActivity>(intent).use {
        onView(withText(row.detail)).check(matches(isDisplayed()))
        onView(withText(row.title)).check(matches(isDisplayed()))
      }
    }
  }
}
