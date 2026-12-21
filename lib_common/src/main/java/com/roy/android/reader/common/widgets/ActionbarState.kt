package com.roy.android.reader.common.widgets

import android.graphics.Color
import android.view.MenuItem
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import com.roy.android.reader.common.R

/** Each page owns its configuration. Only the currently displayed page can update the window's bar. */
class ActionbarState(@IdRes internal val menuButtonId: Int) {
  internal data class Navigation(val icon: MenuDrawable.Icon, val description: String, val click: () -> Unit)
  internal data class Action(
    @IdRes val id: Int,
    @DrawableRes val icon: Int,
    val description: String,
    val click: (() -> Unit)? = null,
    @MenuRes val menu: Int = 0,
    val onItem: ((MenuItem) -> Boolean)? = null
  )
  internal data class Search(val hint: String, val clear: String, val close: String)
  internal data class Colors(val primary: Int, val onPrimary: Int, val accent: Int, val onAccent: Int)

  internal var changed: (() -> Unit)? = null
  internal var back: (() -> Unit)? = null
  internal var navigation: Navigation? = null
    private set
  internal var action: Action? = null
    private set
  internal var search: Search? = null
    private set
  internal var colors = Colors(Color.TRANSPARENT, Color.BLACK, Color.TRANSPARENT, Color.BLACK)
    private set
  internal var searchText = ""
  internal var requestKeyboard = false

  var animated = true
  var title: CharSequence? = null
    set(value) {
      field = value
      changed?.invoke()
    }
  var subtitle: CharSequence? = null
    set(value) {
      field = value
      changed?.invoke()
    }
  var actionEnabled = true
    set(value) {
      field = value
      changed?.invoke()
    }

  /** When set, search uses the existing navigation button instead of a leading magnifier. */
  var searchBackDescription: String? = null
  var searchOpen = false
    internal set
  var onSearchChanged: (String) -> Unit = {}
  var onSearchMode: (Boolean) -> Unit = {}

  fun navigation(icon: MenuDrawable.Icon, description: String, click: () -> Unit) {
    navigation = Navigation(icon, description, click)
    changed?.invoke()
  }

  fun action(@IdRes id: Int, @DrawableRes icon: Int, description: String, click: () -> Unit) {
    search = null
    action = Action(id, icon, description, click)
    changed?.invoke()
  }

  fun overflow(@IdRes id: Int, @MenuRes menu: Int, description: String, onItem: (MenuItem) -> Boolean) {
    search = null
    action = Action(id, R.drawable.ic_bar_more, description, menu = menu, onItem = onItem)
    changed?.invoke()
  }

  fun enableSearch(@IdRes id: Int, description: String, hint: String, clear: String, close: String) {
    search = Search(hint, clear, close)
    action = Action(id, R.drawable.ic_bar_search, description)
    changed?.invoke()
  }

  fun restoreSearch(text: String, focus: Boolean) {
    searchText = text
    searchOpen = true
    requestKeyboard = focus
    onSearchMode(true)
  }

  // A detached render must never replace the shared bar's callbacks or own its focus.
  fun preview(label: CharSequence, primary: Int, onPrimary: Int): ActionbarState = ActionbarState(menuButtonId).also {
    it.animated = false
    it.title = title
    it.subtitle = label
    it.navigation = navigation?.copy(click = {})
    it.action = action?.copy(click = null, onItem = null)
    it.actionEnabled = actionEnabled
    it.colors = colors.copy(primary = primary, onPrimary = onPrimary)
  }

  fun handleBack() {
    back?.invoke()
  }

  fun colors(background: Int, foreground: Int, accent: Int, onAccent: Int) {
    colors = Colors(background, foreground, accent, onAccent)
    changed?.invoke()
  }
}
