package com.roy.android.reader

import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.descendants
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.R as CommonR
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.util.Dimensions.dpi
import com.roy.android.reader.common.util.ViewUtils
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.common.widgets.MenuDrawable
import com.roy.android.reader.data.Task
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.about.LicensesActivity
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.main.DrawerItem
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.main.MainActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.reader.ReaderMotion
import lib.roy.android.ktv.base.VirtualActivity
import lib.roy.android.ktv.widget.ActivityLayout
import org.hamcrest.CoreMatchers.allOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityNavigationTest {
  @Test
  fun settingsReturnsToShelfWithTheSameBar() {
    ActivityScenario.launch(LauncherActivity::class.java).use {
      val bar = currentBar(MenuDrawable.Icon.MENU)
      openDrawerItem(DrawerItem.SETTINGS)
      awaitPage(SettingsActivity::class.java)
      assertSame(bar, currentBar(MenuDrawable.Icon.BACK))
      onView(allOf(withText(R.string.settings), isDisplayed())).check(matches(isDisplayed()))
      onView(allOf(withContentDescription(R.string.back), isDisplayed())).perform(click())
      awaitPage(MainActivity::class.java)
      assertSame(bar, currentBar(MenuDrawable.Icon.MENU))
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun firstShelfSearchPreparesTheHiddenLayerBeforeRevealingIt() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val bar = currentBar(MenuDrawable.Icon.MENU)
      openSearchAndCheckReveal(scenario, bar)
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      onView(withId(R.id.search)).perform(awaitClickInterval())
      openSearchAndCheckReveal(scenario, bar)
    }
  }

  @Test
  fun shelfSearchStillRevealsAfterReturningFromSettings() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val bar = currentBar(MenuDrawable.Icon.MENU)
      openDrawerItem(DrawerItem.SETTINGS)
      awaitPage(SettingsActivity::class.java)
      pressBack()
      awaitPage(MainActivity::class.java)
      openSearchAndCheckReveal(scenario, bar)
      assertSame(bar, currentBar(MenuDrawable.Icon.BACK))
      onView(allOf(withContentDescription(R.string.back), isDisplayed())).perform(click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      assertSame(bar, currentBar(MenuDrawable.Icon.MENU))
    }
  }

  @Test
  fun backClosesDrawerBeforeLeavingShelf() {
    ActivityScenario.launch(LauncherActivity::class.java).use {
      onView(withId(R.id.drawer_toggle)).perform(click())
      onView(withId(R.id.shelf_drawer_list)).perform(awaitDrawer())
      pressBack()
      onView(withId(R.id.shelf_drawer_list)).perform(awaitVisibility(false))
      awaitPage(MainActivity::class.java)
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun centerSwipeDrivesTheDrawerAndMenuIconTogether() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val bar = currentBar(MenuDrawable.Icon.MENU)
      scenario.onActivity { host ->
        val shelf = host.current as MainActivity
        val drawer = requireNotNull(host.findViewById<DrawerLayout>(R.id.shelf_drawer))
        val panel = requireNotNull(host.findViewById<View>(R.id.shelf_drawer_list))
        val navigation = requireNotNull(bar.findViewById<ImageView>(R.id.drawer_toggle))
        val icon = navigation.drawable as MenuDrawable
        val rtl = View.LAYOUT_DIRECTION_RTL == drawer.layoutDirection
        val down = SystemClock.uptimeMillis() - 100L
        fun touch(action: Int, time: Long, x: Float) {
          val location = if (rtl) { 1f - x } else { x }
          val event = MotionEvent.obtain(down, down + time, action, drawer.width * location, drawer.height * .5f, 0)
          try {
            assertTrue(drawer.dispatchTouchEvent(event))
          } finally {
            event.recycle()
          }
        }
        touch(MotionEvent.ACTION_DOWN, 0L, .5f)
        touch(MotionEvent.ACTION_MOVE, 16L, .56f)
        touch(MotionEvent.ACTION_MOVE, 32L, .68f)
        if (ReaderMotion.enabled(host) && !host.appearance.value.eink) {
          val visible = if (rtl) { drawer.width - panel.left } else { panel.right }
          assertTrue(visible in 1 until panel.width)
          assertEquals(visible.toFloat() / panel.width, shelf.actionbar.drawerOffset, .001f)
          assertEquals(MenuDrawable.Icon.BACK, icon.icon)
        }
        touch(MotionEvent.ACTION_MOVE, 48L, .78f)
        touch(MotionEvent.ACTION_MOVE, 64L, .88f)
        touch(MotionEvent.ACTION_MOVE, 80L, .96f)
        touch(MotionEvent.ACTION_UP, 96L, .99f)
      }
      onView(withId(R.id.shelf_drawer_list)).perform(awaitDrawer())
      assertSame(bar, currentBar(MenuDrawable.Icon.BACK))
      onView(withId(R.id.drawer_toggle)).check(matches(withContentDescription(R.string.close_navigation_drawer)))
      pressBack()
      onView(withId(R.id.shelf_drawer_list)).perform(awaitVisibility(false))
      assertSame(bar, currentBar(MenuDrawable.Icon.MENU))
      onView(withId(R.id.drawer_toggle)).check(matches(withContentDescription(R.string.open_navigation_drawer)))
    }
  }

  @Test
  fun drawerThemeShortcutPushesImmediatelyAndClosesOnlyBehindTheDestination() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      showDrawerItem(DrawerItem.THEME)
      val unexpectedSlides = mutableListOf<Float>()
      var closedWhileHidden = false
      scenario.onActivity { host ->
        val shelf = host.current as MainActivity
        val root = shelf.pageRoot as ViewGroup
        val button = root.descendants.single { R.id.drawer_theme == it.id } as ViewGroup
        val lastVisible = button.children.last { View.VISIBLE == it.visibility }
        assertTrue(withText(R.string.theme).matches(lastVisible))
        val panel = root.descendants.single { R.id.shelf_drawer_list == it.id }
        val drawer = panel.parent as DrawerLayout
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
          override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
            if (1f != slideOffset && (0f != slideOffset || root.isShown)) {
              unexpectedSlides.add(slideOffset)
            }
          }

          override fun onDrawerClosed(drawerView: View) {
            closedWhileHidden = !root.isShown
          }
        })
        // With animations off the destination can finish entering before performClick returns.
        var openAtPause = false
        shelf.lifecycle.addObserver(LifecycleEventObserver { _, event ->
          if (Lifecycle.Event.ON_PAUSE == event) {
            openAtPause = drawer.isDrawerOpen(panel) && unexpectedSlides.isEmpty()
          }
        })
        assertTrue(button.performClick())
        assertFalse(shelf.isResumed)
        assertTrue(openAtPause)
        assertEquals(root.isShown, drawer.isDrawerVisible(panel))
      }
      awaitPage(ThemeActivity::class.java)
      scenario.onActivity {
        assertTrue("Unexpected drawer movement $unexpectedSlides", unexpectedSlides.isEmpty())
        assertTrue(closedWhileHidden)
      }
      assertDrawerClosed()
      currentBar(MenuDrawable.Icon.BACK)
      onView(withText(R.string.theme_preview)).check(matches(isDisplayed()))
      onView(withId(R.id.theme_modes)).check(matches(isDisplayed()))
      pressBack()
      awaitPage(MainActivity::class.java)
      assertDrawerClosed()
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun drawerBooksShortcutDismissesTheDrawerWithoutLeavingTheShelf() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      showDrawerItem(DrawerItem.HEADER)
      lateinit var shelf: MainActivity
      scenario.onActivity { host ->
        shelf = host.current as MainActivity
        val root = shelf.pageRoot as ViewGroup
        val panel = root.descendants.single { R.id.shelf_drawer_list == it.id }
        val animated = ReaderMotion.enabled(host) && !host.repo.options.value.palette(host).eink
        assertTrue(root.descendants.single { R.id.drawer_books == it.id }.performClick())
        assertTrue(shelf.isResumed)
        assertEquals(animated, (panel.parent as DrawerLayout).isDrawerVisible(panel))
      }
      onView(withId(R.id.shelf_drawer_list)).perform(awaitVisibility(false))
      awaitPage(MainActivity::class.java)
      scenario.onActivity { host -> assertSame(shelf, host.current) }
      assertDrawerClosed()
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun aboutShowsInstalledVersionAndOpensLicenses() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    @Suppress("DEPRECATION")
    val version = requireNotNull(context.packageManager.getPackageInfo(context.packageName, 0).versionName)
    ActivityScenario.launch(LauncherActivity::class.java).use {
      openDrawerItem(DrawerItem.ABOUT)
      awaitPage(AboutActivity::class.java)
      currentBar(MenuDrawable.Icon.BACK)
      onView(withId(R.id.about_icon)).check(matches(isDisplayed()))
      onView(withId(R.id.about_version)).check(matches(withSubstring(version)))
      onView(withId(R.id.about_licenses)).perform(scrollTo(), click())
      awaitPage(LicensesActivity::class.java)
      onView(allOf(withId(R.id.list), isDisplayed())).check(matches(isDisplayed()))
      onView(allOf(withText(R.string.licenses), isDisplayed())).check(matches(isDisplayed()))
      pressBack()
      awaitPage(AboutActivity::class.java)
      onView(withId(R.id.about_name)).perform(scrollTo()).check(matches(withText(R.string.app_name)))
      pressBack()
      awaitPage(MainActivity::class.java)
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun recreateSettings() {
    launchPage(SettingsActivity()).use { scenario ->
      scenario.recreate()
      awaitPage(SettingsActivity::class.java)
      onView(allOf(withText(R.string.settings), isDisplayed())).check(matches(isDisplayed()))
      pressBack()
      awaitPage(MainActivity::class.java)
    }
  }

  @Test
  fun repeatedPagesRetainSeparatePresentersAcrossRecreation() {
    launchPage(SettingsActivity()).use { scenario ->
      lateinit var first: SettingsActivity
      lateinit var second: SettingsActivity
      scenario.onActivity { host ->
        first = host.current as SettingsActivity
        second = SettingsActivity()
        assertTrue(first.presentActivity(second, animated = false))
        assertSame(second, host.current)
        assertFalse(second.presentActivity(first, animated = false))
        assertFalse(first.pagePresenter.isAttached)
        assertTrue(second.pagePresenter.isAttached)
        assertNotSame(first.pagePresenter, second.pagePresenter)
        assertEquals(Lifecycle.State.CREATED, first.lifecycle.currentState)
        assertFalse(first.presentActivity(AboutActivity()))
      }
      scenario.recreate()
      scenario.onActivity { host ->
        assertEquals(Lifecycle.State.DESTROYED, first.viewLifecycleOwner.lifecycle.currentState)
        assertEquals(Lifecycle.State.DESTROYED, second.viewLifecycleOwner.lifecycle.currentState)
        val top = host.current as SettingsActivity
        assertNotSame(second, top)
        assertSame(second.pagePresenter, top.pagePresenter)
        top.finish(animated = false)
        assertEquals(Lifecycle.State.DESTROYED, top.lifecycle.currentState)
        assertTrue(second.pagePresenter.isClosed)
        assertFalse(second.pagePresenter.isAttached)
        assertSame(first.pagePresenter, (host.current as SettingsActivity).pagePresenter)
        assertTrue(first.pagePresenter.isAttached)
      }
    }
  }

  @Test
  fun shelfSearchReusesTheMenuButtonAndBackClosesANonemptyQuery() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val bar = currentBar(MenuDrawable.Icon.MENU)
      lateinit var navigation: ImageView
      lateinit var icon: MenuDrawable
      scenario.onActivity {
        navigation = bar.descendants.single { R.id.drawer_toggle == it.id } as ImageView
        icon = navigation.drawable as MenuDrawable
      }
      onView(withId(R.id.search)).perform(click())
      onView(withId(CommonR.id.clear)).perform(awaitVisibility(true))
      onView(withId(CommonR.id.query)).perform(replaceText("Reader"))
      scenario.onActivity { host ->
        assertTrue(navigation.isShown)
        assertSame(icon, navigation.drawable)
        assertEquals(MenuDrawable.Icon.BACK, icon.icon)
        assertEquals(host.getString(R.string.back), navigation.contentDescription)
        val layer = bar.descendants.single { CommonR.id.search_layer == it.id }
        val query = bar.descendants.single { CommonR.id.query == it.id } as TextView
        val barBounds = Rect()
        val layerBounds = Rect()
        val buttonBounds = Rect()
        val queryBounds = Rect()
        assertTrue(bar.getGlobalVisibleRect(barBounds))
        assertTrue(layer.getGlobalVisibleRect(layerBounds))
        assertTrue(navigation.getGlobalVisibleRect(buttonBounds))
        assertTrue(query.getGlobalVisibleRect(queryBounds))
        assertEquals(barBounds, layerBounds)
        assertTrue(layerBounds.contains(buttonBounds))
        assertFalse(Rect.intersects(buttonBounds, queryBounds))
        val inset = if (View.LAYOUT_DIRECTION_RTL == bar.layoutDirection) {
          barBounds.right - queryBounds.right
        } else {
          queryBounds.left - barBounds.left
        }
        assertEquals(72.dpi, inset)
        assertEquals(Gravity.CENTER_VERTICAL, query.gravity and Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(query.paddingTop, query.paddingBottom)
        assertFalse(query.includeFontPadding)
      }
      onView(allOf(withContentDescription(R.string.back), isDisplayed())).perform(click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false)).check(matches(withText("")))
      onView(withId(R.id.drawer_toggle)).check(matches(isDisplayed()))
      scenario.onActivity { host ->
        assertSame(navigation, bar.descendants.single { R.id.drawer_toggle == it.id })
        assertSame(icon, navigation.drawable)
        assertEquals(MenuDrawable.Icon.MENU, icon.icon)
        assertEquals(host.getString(R.string.open_navigation_drawer), navigation.contentDescription)
      }
      assertDrawerClosed()
    }
  }

  @Test
  fun archiveSearchKeepsItsMagnifierAndRestoresBack() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      openDrawerItem(DrawerItem.ARCHIVE)
      awaitPage(ArchiveActivity::class.java)
      val bar = currentBar(MenuDrawable.Icon.BACK)
      openSearchAndCheckReveal(scenario, bar)
      onView(withId(CommonR.id.magnifier)).check(matches(isDisplayed()))
      scenario.onActivity {
        val layer = bar.descendants.single { CommonR.id.search_layer == it.id }
        assertEquals(0, layer.paddingStart)
        assertEquals(bar.width, layer.width)
        assertFalse(bar.descendants.filterIsInstance<ImageView>().single { it.drawable is MenuDrawable }.isShown)
      }
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      onView(allOf(withContentDescription(R.string.back), isDisplayed())).perform(click())
      awaitPage(MainActivity::class.java)
      assertSame(bar, currentBar(MenuDrawable.Icon.MENU))
    }
  }

  @Test
  fun interruptedSearchSettlesAndUnlocksTheDrawer() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      val bar = currentBar(MenuDrawable.Icon.MENU)
      scenario.onActivity {
        // Pause on the same frame as the click so Espresso cannot wait for the reveal to finish.
        val query = bar.descendants.single { CommonR.id.query == it.id }
        val clear = bar.descendants.single { CommonR.id.clear == it.id }
        bar.descendants.single { R.id.search == it.id }.performClick()
        bar.suspendInput()
        bar.resumeInput()
        assertTrue(null == bar.descendants.single { CommonR.id.search_layer == it.id }.clipBounds)
        assertTrue(query.isEnabled && clear.isShown)
        clear.performClick()
        bar.suspendInput()
        bar.resumeInput()
        assertFalse(query.isShown)
      }
      openDrawerItem(DrawerItem.SETTINGS)
      awaitPage(SettingsActivity::class.java)
    }
  }

  @Test
  fun searchSurvivesAVisitToAnotherPageWithoutLeakingIntoItsBar() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      onView(withId(R.id.search)).perform(click())
      onView(withId(CommonR.id.clear)).perform(awaitVisibility(true))
      onView(withId(CommonR.id.query)).perform(replaceText("Reader"))
      closeSoftKeyboard()
      scenario.onActivity { host ->
        assertTrue(requireNotNull(host.current).presentActivity(AboutActivity()))
      }
      awaitPage(AboutActivity::class.java)
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      pressBack()
      awaitPage(MainActivity::class.java)
      currentBar(MenuDrawable.Icon.BACK)
      onView(withId(CommonR.id.query)).check(matches(withText("Reader"))).check(matches(isDisplayed()))
    }
  }

  @Test
  fun restoreSearchThenClearAndClose() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      onView(withId(R.id.search)).perform(click())
      onView(withId(CommonR.id.clear)).perform(awaitVisibility(true))
      onView(withId(CommonR.id.search_layer)).perform(awaitSearchPrimary())
      onView(withId(CommonR.id.query)).perform(replaceText("Reader"))
      closeSoftKeyboard()
      scenario.recreate()
      onView(withId(CommonR.id.search_layer)).perform(awaitSearchPrimary())
      currentBar(MenuDrawable.Icon.BACK)
      onView(withId(CommonR.id.query)).check(matches(withText("Reader")))
      onView(withId(CommonR.id.clear)).perform(click())
      onView(withId(CommonR.id.query)).check(matches(withText(""))).check(matches(isDisplayed()))
      onView(withId(CommonR.id.clear)).perform(awaitClickInterval(), click())
      onView(withId(CommonR.id.query)).perform(awaitVisibility(false))
      onView(withId(R.id.search)).check(matches(isDisplayed()))
    }
  }

  @Test
  fun listPagesLazilyCreateAndReuseTheirOwnLoadingViews() {
    ActivityScenario.launch(LauncherActivity::class.java).use { scenario ->
      scenario.onActivity { host ->
        val shelf = host.current as MainActivity
        val root = shelf.pageRoot as ViewGroup
        val list = root.descendants.single { R.id.list == it.id }
        val accessibility = list.importantForAccessibility
        shelf.showTask(null)
        assertFalse(root.descendants.any { R.id.import_loading == it.id })
        val preparing = Task(host.getString(R.string.import_preparing), importing = true)
        shelf.showTask(preparing)
        val card = root.descendants.single { R.id.import_loading == it.id } as ViewGroup
        assertEquals(View.VISIBLE, card.visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, list.importantForAccessibility)
        val meter = card.descendants.filterIsInstance<ProgressBar>().single()
        val name = "2/3 · Reader.txt"
        shelf.showTask(Task(name, 50, importing = true))
        assertTrue(card.descendants.filterIsInstance<TextView>().any { name == it.text.toString() })
        assertFalse(meter.isIndeterminate)
        assertEquals(50, meter.progress)
        shelf.showTask(null)
        assertEquals(View.GONE, card.visibility)
        assertEquals(accessibility, list.importantForAccessibility)
        shelf.showTask(preparing)
        assertSame(card, root.descendants.single { R.id.import_loading == it.id })
        assertEquals(View.VISIBLE, card.visibility)
        assertEquals(0, meter.progress)
        shelf.showTask(null)

        val settings = SettingsActivity()
        assertTrue(shelf.presentActivity(settings, animated = false))
        val other = settings.pageRoot as ViewGroup
        settings.showTask(Task(name, 50))
        assertFalse(other.descendants.any { R.id.import_loading == it.id })
        settings.showTask(preparing)
        val overlay = other.descendants.single { R.id.import_loading == it.id }
        assertNotSame(card, overlay)
        assertEquals(View.VISIBLE, overlay.visibility)
        settings.showTask(null)
        assertEquals(View.GONE, overlay.visibility)
      }
    }
  }

  @Test
  fun mainFabCanReverseBeforeTheDefaultClickInterval() {
    ActivityScenario.launch(LauncherActivity::class.java).use {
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
    ActivityScenario.launch(LauncherActivity::class.java).use {
      onView(withId(R.id.menu_fab)).perform(click())
      onView(withId(R.id.menu_network)).perform(awaitVisibility(true), click())
      onView(withId(R.id.menu_actions)).perform(awaitVisibility(false))
      onView(withId(R.id.menu_fab)).perform(click())
      onView(withId(R.id.menu_device)).perform(awaitVisibility(true), click())
      awaitPage(ImportActivity::class.java)
      onView(withText(R.string.import_books)).check(matches(isDisplayed()))
      pressBack()
      awaitPage(MainActivity::class.java)
      onView(withText(R.string.shelf)).check(matches(isDisplayed()))
    }
  }

  private fun currentBar(icon: MenuDrawable.Icon): Actionbar {
    lateinit var bar: Actionbar
    onView(withId(R.id.bar)).check { view, missing ->
      if (null != missing) {
        throw missing
      }
      bar = view as Actionbar
      val slot = bar.parent as View
      assertEquals(3.dpf, slot.elevation, 0f)
      assertEquals(0f, bar.elevation, 0f)
      val position = IntArray(2)
      slot.getLocationInWindow(position)
      assertEquals(0, position[1])
      val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      val inset = requireNotNull(ViewCompat.getRootWindowInsets(slot)).getInsets(types).top
      assertEquals(inset, slot.paddingTop)
      assertEquals(inset, bar.top)
      assertEquals(64.dpi, bar.height)
      assertEquals(inset + bar.height, slot.height)
      assertEquals((slot.background as ColorDrawable).color, (bar.background as ColorDrawable).color)
      // View initializes alpha before the provider supplies the shape.
      val outline = Outline().apply { this.alpha = 1f }
      requireNotNull(slot.outlineProvider).getOutline(slot, outline)
      val bounds = Rect()
      assertTrue(outline.getRect(bounds))
      assertTrue(0f < outline.alpha)
      assertEquals(Rect(0, 0, slot.width, slot.height), bounds)
      val arrow = bar.descendants.filterIsInstance<ImageView>().map { it.drawable }.filterIsInstance<MenuDrawable>().single()
      assertEquals(icon, arrow.icon)
    }
    return bar
  }

  private fun openDrawerItem(item: DrawerItem) {
    showDrawerItem(item)
    onView(withId(item.viewId)).perform(click())
  }

  private fun showDrawerItem(item: DrawerItem) {
    onView(withId(R.id.drawer_toggle)).perform(click())
    onView(withId(R.id.shelf_drawer_list)).perform(awaitDrawer(item.ordinal))
  }

  private fun assertDrawerClosed() {
    // The shelf stays attached under the destination. isShown alone would miss a partially open drawer.
    onView(withId(R.id.shelf_drawer_list)).check { list, missing ->
      if (null != missing) {
        throw missing
      }
      val panel = requireNotNull(list)
      assertFalse((panel.parent as DrawerLayout).isDrawerVisible(panel))
    }
  }

  private fun awaitDrawer(position: Int = 0) = object : ViewAction {
    override fun getConstraints() = isAssignableFrom(RecyclerView::class.java)
    override fun getDescription() = "Wait for the shelf drawer and scroll to row $position"

    override fun perform(controller: UiController, view: View) {
      val list = view as RecyclerView
      val drawer = list.parent as DrawerLayout
      val deadline = SystemClock.uptimeMillis() + 5000L
      while (!drawer.isDrawerOpen(list)) {
        if (SystemClock.uptimeMillis() >= deadline) {
          throw AssertionError("The shelf drawer did not open")
        }
        controller.loopMainThreadForAtLeast(16L)
      }
      (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(position, 0)
      controller.loopMainThreadForAtLeast(32L)
    }
  }

  // KTV keeps covered views attached. Wait until the incoming page owns navigation.
  private fun awaitPage(type: Class<out VirtualActivity>) {
    onView(withId(R.id.activities)).perform(object : ViewAction {
      override fun getConstraints() = isAssignableFrom(ActivityLayout::class.java)
      override fun getDescription() = "Wait for " + type.simpleName

      override fun perform(controller: UiController, view: View) {
        val layout = view as ActivityLayout
        val deadline = SystemClock.uptimeMillis() + 5000L
        while (!type.isInstance(layout.currentActivity) || Lifecycle.State.RESUMED != layout.currentActivity?.lifecycle?.currentState) {
          if (SystemClock.uptimeMillis() >= deadline) {
            throw AssertionError("Expected " + type.simpleName + ", found " + layout.currentActivity)
          }
          controller.loopMainThreadForAtLeast(16L)
        }
      }
    })
  }

  private fun openSearchAndCheckReveal(scenario: ActivityScenario<LauncherActivity>, bar: Actionbar) {
    scenario.onActivity { host ->
      val query = bar.descendants.single { CommonR.id.query == it.id }
      val clear = bar.descendants.single { CommonR.id.clear == it.id }
      val palette = host.repo.options.value.palette(host)
      val motion = bar.isHardwareAccelerated && ReaderMotion.enabled(host) && !palette.eink
      // Waiting for Espresso to idle would make a skipped reveal look like a completed one.
      assertTrue(bar.descendants.single { R.id.search == it.id }.performClick())
      assertTrue(query.isShown)
      if (motion) {
        val layer = bar.descendants.single { CommonR.id.search_layer == it.id }
        val tint = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(palette.action, 51), palette.brand)
        assertEquals(tint, (layer.background as ColorDrawable).color)
        assertEquals(Rect(), layer.clipBounds)
        assertFalse(query.isEnabled)
        assertFalse(clear.isShown)
      }
    }
    onView(withId(CommonR.id.clear)).perform(awaitVisibility(true))
    scenario.onActivity {
      val layer = bar.descendants.single { CommonR.id.search_layer == it.id }
      assertTrue(null == layer.clipBounds)
      assertTrue(bar.descendants.single { CommonR.id.query == it.id }.isEnabled)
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
