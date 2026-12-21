package com.roy.android.reader

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lib.roy.ktv.base.VirtualActivity
import lib.roy.ktv.navigation.ActivityRoutes
import lib.roy.ktv.navigation.VirtualActivityStack
import lib.roy.ktv.widget.ActivityLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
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

  private class Page(val name: String, args: Bundle = Bundle.EMPTY) : VirtualActivity(args) {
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

    fun open(page: Page) = navigator.presentActivity(page, animated = false)
    fun replaceWith(page: Page) = navigator.replaceActivity(page, animated = false)
    fun back(value: String) = navigator.pop(Bundle().apply { this.putString(KEY_RESULT, value) }, animated = false)
  }

  private object Routes : ActivityRoutes {
    override fun key(activity: VirtualActivity) = (activity as Page).name
    override fun supports(key: String, args: Bundle) = key in setOf(ROOT, SEARCH, READER)
    override fun restore(key: String, args: Bundle) = Page(key, args)
  }

  private class Host(saved: Bundle? = null) : LifecycleOwner, AutoCloseable {
    override val lifecycle = LifecycleRegistry(this)
    private val stack = VirtualActivityStack()
    val layout = ActivityLayout(InstrumentationRegistry.getInstrumentation().targetContext)
    val root = Page(ROOT)
    val current get() = layout.currentActivity as Page

    init {
      layout.bind(this, stack, root, Routes, saved)
      lifecycle.currentState = Lifecycle.State.RESUMED
    }

    override fun close() {
      lifecycle.currentState = Lifecycle.State.DESTROYED
      stack.close()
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
