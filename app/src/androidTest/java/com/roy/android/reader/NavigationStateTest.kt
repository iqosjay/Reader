package com.roy.android.reader

import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.modules.main.LauncherActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import lib.roy.android.ktv.base.VirtualActivity
import lib.roy.android.ktv.navigation.ActivityRoutes
import lib.roy.android.ktv.navigation.PageTransitionListener
import lib.roy.android.ktv.navigation.VirtualActivityStack
import lib.roy.android.ktv.widget.ActivityLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationStateTest {
  private companion object {
    const val ROOT = "root"
    const val SEARCH = "search"
    const val READER = "reader"
    const val KEY_QUERY = "query"
    const val KEY_RESULT = "value"
    const val KEY_BOOK = "book"
  }

  private class Page(val name: String, args: Bundle = Bundle.EMPTY, override val verticalTransition: Boolean = false) : VirtualActivity(args) {
    val results = mutableListOf<String>()
    var query = ""

    override fun onCreate() {
      super.onCreate()
      setContentView(View(context))
      query = savedPageState?.getString(KEY_QUERY).orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
      outState.putString(KEY_QUERY, query)
    }

    override fun onPageResult(result: Any) {
      results.add((result as Bundle).getString(KEY_RESULT).orEmpty())
    }

    fun open(page: Page, animated: Boolean = false) = navigator.presentActivity(page, animated = animated)
    fun replaceWith(page: Page) = navigator.replaceActivity(page, animated = false)
    fun back(value: String) = navigator.pop(Bundle().apply { this.putString(KEY_RESULT, value) }, animated = false)
  }

  private object Routes : ActivityRoutes {
    override fun key(activity: VirtualActivity) = (activity as Page).name
    override fun supports(key: String, args: Bundle) = key in setOf(ROOT, SEARCH, READER)
    override fun restore(key: String, args: Bundle) = Page(key, args)
  }

  private class TransitionLog : PageTransitionListener {
    val pages = mutableListOf<String>()
    val states = mutableListOf<Lifecycle.State>()
    val directions = mutableListOf<Pair<Boolean, Boolean>>()
    val fractions = mutableListOf<Float>()
    val searchReady = CountDownLatch(1)
    var detached = false

    override fun onPrepare(from: VirtualActivity, to: VirtualActivity, forward: Boolean, vertical: Boolean) {
      directions.add(forward to vertical)
    }

    override fun onProgress(fraction: Float) {
      fractions.add(fraction)
    }

    override fun onSettled(page: VirtualActivity) {
      val name = (page as Page).name
      pages.add(name)
      states.add(page.lifecycle.currentState)
      if (SEARCH == name) {
        searchReady.countDown()
      }
    }

    override fun onDetached() {
      detached = true
    }
  }

  private class Host(saved: Bundle? = null, listener: PageTransitionListener? = null) : LifecycleOwner, AutoCloseable {
    override val lifecycle = LifecycleRegistry(this)
    private val stack = VirtualActivityStack()
    val layout = ActivityLayout(InstrumentationRegistry.getInstrumentation().targetContext)
    val root = Page(ROOT)
    val current get() = layout.currentActivity as Page

    init {
      layout.let {
        it.transitionListener = listener
        it.bind(this, stack, root, Routes, saved)
      }
      lifecycle.currentState = Lifecycle.State.RESUMED
    }

    override fun close() {
      lifecycle.currentState = Lifecycle.State.DESTROYED
      stack.close()
    }
  }

  @Test
  fun instantNavigationSettlesBeforeResumeAndRecreationBindsOnlyTheTopPage() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val log = TransitionLog()
      val host = Host(listener = log)
      val saved = host.use {
        // Without a window even an animated request must settle immediately.
        assertTrue(host.root.open(Page(SEARCH), animated = true))
        assertTrue(host.current.replaceWith(Page(READER)))
        val state = host.layout.saveState()
        assertTrue(host.current.back(READER))
        assertEquals(listOf(READER), host.root.results)
        state
      }
      assertEquals(listOf(ROOT, SEARCH, READER, ROOT), log.pages)
      assertTrue(log.states.all { Lifecycle.State.RESUMED > it })
      assertTrue(log.directions.isEmpty() && log.fractions.isEmpty())
      assertTrue(log.detached)
      assertNull(host.layout.transitionListener)

      val restored = TransitionLog()
      Host(saved, restored).use {
        assertEquals(listOf(READER), restored.pages)
        assertTrue(it.layout.popToRoot(animated = false))
        assertEquals(listOf(READER, ROOT), restored.pages)
      }
    }
  }

  @Test
  fun verticalTransitionSharesTheAnimatorAndSettlesOnPause() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      lateinit var host: Host
      val log = TransitionLog()
      val animated = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
      scenario.onActivity { activity ->
        host = Host(listener = log)
        val size = ViewGroup.LayoutParams.MATCH_PARENT
        activity.addContentView(host.layout, ViewGroup.LayoutParams(size, size))
        assertTrue(host.root.open(Page(SEARCH, verticalTransition = true), animated = true))
      }
      try {
        assertTrue(log.searchReady.await(5, TimeUnit.SECONDS))
        scenario.onActivity {
          if (animated) {
            assertEquals(listOf(true to true), log.directions)
            assertEquals(0f, log.fractions.first(), 0f)
            assertEquals(1f, log.fractions.last(), 0f)
            assertTrue(log.fractions.zipWithNext().all { (a, b) -> a <= b })
          } else {
            assertTrue(log.directions.isEmpty() && log.fractions.isEmpty())
          }
          assertTrue(host.layout.popToRoot())
          // Pause before the return animation's first draw.
          host.lifecycle.currentState = Lifecycle.State.STARTED
          if (animated) {
            assertEquals(listOf(true to true, false to true), log.directions)
          }
          assertEquals(listOf(ROOT, SEARCH, ROOT), log.pages)
          assertSame(host.root, host.current)
        }
      } finally {
        scenario.onActivity {
          (host.layout.parent as? ViewGroup)?.removeView(host.layout)
          host.close()
        }
      }
    }
  }

  @Test
  fun savedStackRecreatesPagesAndDeliversResultsOnlyOnce() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val search = Page(SEARCH, Bundle().apply { this.putString(KEY_BOOK, "a") })
      val saved = Host().use { host ->
        assertTrue(host.root.open(search))
        assertSame(search, host.current)
        search.query = "chapter"
        host.layout.saveState()
      }
      Host(saved).use { host ->
        val restored = host.current
        assertNotSame(search, restored)
        assertEquals("chapter", restored.query)
        assertEquals("a", restored.args.getString(KEY_BOOK))
        assertFalse(search.open(Page(SEARCH)))
        assertTrue(restored.replaceWith(Page(READER)))
        assertTrue(host.current.back("offset"))
        assertSame(host.root, host.current)
        host.lifecycle.currentState = Lifecycle.State.CREATED
        host.lifecycle.currentState = Lifecycle.State.RESUMED
        assertEquals(listOf("offset"), host.root.results)
      }
    }
  }

  @Test
  fun unknownSavedPageFallsBackToLastValidEntry() {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val saved = Host().use { host ->
        assertTrue(host.root.open(Page(READER)))
        assertTrue(host.current.open(Page(SEARCH)))
        host.layout.saveState()
      }
      checkNotNull(saved.getBundle("2")).putString("type", "obsolete")
      Host(saved).use { host ->
        assertEquals(READER, host.current.name)
        assertTrue(host.layout.popToRoot(animated = false))
        assertSame(host.root, host.current)
      }
    }
  }
}
