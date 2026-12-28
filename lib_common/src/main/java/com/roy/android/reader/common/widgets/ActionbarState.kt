package com.roy.android.reader.common.widgets

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import androidx.core.view.isVisible
import com.roy.android.reader.common.R

/** Each page owns its configuration. Only the currently displayed page can update the window's bar. */
class ActionbarState(@IdRes internal val menuButtonId: Int) {
  internal class Navigation(val icon: MenuDrawable.Icon, val description: String) {
    var onClick: (() -> Unit)? = null
  }

  internal class Action(@IdRes val id: Int, @DrawableRes val icon: Int, val description: String) {
    @MenuRes var menu: Int = 0
    var drawable: Drawable? = null
    var onClick: ((View) -> Unit)? = null
    var onItem: ((MenuItem) -> Boolean)? = null
    var onLongClick: ((View) -> Unit)? = null
  }

  internal data class Search(val hint: String, val clear: String, val close: String)
  internal data class Colors(val primary: Int, val onPrimary: Int, val accent: Int, val onAccent: Int)

  internal var changed: (() -> Unit)? = null
  internal var drawerChanged: (() -> Unit)? = null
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
  var drawerCloseDescription: String? = null
  var drawerOffset = 0f
    set(value) {
      val offset = value.coerceIn(0f, 1f)
      if (field != offset) {
        field = offset
        drawerChanged?.invoke()
      }
    }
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
  var onSearchChanged: ((String) -> Unit)? = null
  var onSearchMode: ((Boolean) -> Unit)? = null

  fun navigation(icon: MenuDrawable.Icon, description: String, click: () -> Unit) {
    navigation = Navigation(icon, description).apply { this.onClick = click }
    changed?.invoke()
  }

  fun action(@IdRes id: Int, @DrawableRes icon: Int, description: String, click: () -> Unit) {
    search = null
    action = Action(id, icon, description).apply { this.onClick = { click() } }
    changed?.invoke()
  }

  fun action(@IdRes id: Int, drawable: Drawable, description: String, longClick: (View) -> Unit, click: (View) -> Unit) {
    search = null
    action = Action(id, 0, description).apply {
      this.drawable = drawable
      this.onClick = click
      this.onLongClick = longClick
    }
    changed?.invoke()
  }

  fun overflow(@IdRes id: Int, @MenuRes menu: Int, description: String, onItem: (MenuItem) -> Boolean) {
    search = null
    action = Action(id, R.drawable.ic_bar_more, description).apply {
      this.menu = menu
      this.onItem = onItem
    }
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
    onSearchMode?.invoke(true)
  }

  // The overlay never takes focus or registers the live bar's click and search callbacks.
  fun createPreview(context: Context, label: CharSequence, primary: Int, onPrimary: Int, icon: Drawable? = null): View {
    val navigationIcon = navigation?.icon
    val leading = ImageView(context).apply {
      this.scaleType = ImageView.ScaleType.CENTER
      this.isVisible = null != navigationIcon
      if (null != navigationIcon) {
        this.setImageDrawable(MenuDrawable().apply {
          this.iconColor = onPrimary
          this.setIcon(navigationIcon, animated = false)
        })
      }
    }
    val trailing = ImageView(context).apply { this.scaleType = ImageView.ScaleType.CENTER }
    val content = ActionbarContent(context, leading, trailing)
    // Preview drawables need their own callback, independent of the live action.
    content.bind(this, label, onPrimary, icon)
    return content.toolbar.apply {
      this.setBackgroundColor(primary)
      this.isSaveFromParentEnabled = false
      this.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
  }

  fun handleBack() {
    back?.invoke()
  }

  fun colors(background: Int, foreground: Int, accent: Int, onAccent: Int) {
    colors = Colors(background, foreground, accent, onAccent)
    changed?.invoke()
  }
}
