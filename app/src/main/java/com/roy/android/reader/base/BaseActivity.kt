package com.roy.android.reader.base

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.roy.android.reader.R
import com.roy.android.reader.common.util.Dimensions.dpf
import com.roy.android.reader.common.widgets.ActionbarState
import com.roy.android.reader.common.widgets.MenuDrawable
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import lib.roy.android.ktv.base.VirtualActivity

private const val RESULT_KEY_PREFIX = "reader"

abstract class BaseActivity<IV : IBaseView, P : BasePresenter<IV>>(args: Bundle = Bundle.EMPTY) : VirtualActivity(args), IBaseView {
  protected abstract fun createPresenter(): P

  protected val presenter: P by lazy(LazyThreadSafetyMode.NONE) {
    retained { createPresenter().also { it.initialize(repo, args) } }
  }
  internal val pagePresenter get() = presenter
  internal val pageRoot get() = contentView

  val host get() = context as LauncherActivity
  val repo get() = host.repo
  val window get() = host.window
  val isDestroyed get() = Lifecycle.State.DESTROYED == lifecycle.currentState || host.isDestroyed
  val isFinishing get() = closing || host.isFinishing
  val onBackPressedDispatcher = OnBackPressedDispatcher(Runnable { finish() })
  internal val actionbar = ActionbarState(R.id.drawer_toggle)
  internal var barSlot: FrameLayout? = null
    private set
  private var closing = false
  private val registrations = mutableListOf<Lazy<*>>()

  final override fun onInitialize() {
    val page = presenter
    viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
      @Suppress("UNCHECKED_CAST")
      override fun onStart(owner: LifecycleOwner) {
        page.attach(this@BaseActivity as IV)
      }

      override fun onStop(owner: LifecycleOwner) {
        page.detach()
      }
    })
    // Register before STARTED, including on recreation when a picker is already open.
    registrations.let { pending ->
      pending.forEach { it.value }
      pending.clear()
    }
    ViewCompat.setOnApplyWindowInsetsListener(contentView) { _, insets ->
      val edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
      barSlot?.let { slot ->
        // Grow only the shared surface. Its controls keep their original height below the cutout.
        if (edges.top != slot.paddingTop) {
          val controls = slot.layoutParams.height - slot.paddingTop
          slot.setPadding(0, edges.top, 0, 0)
          slot.layoutParams = slot.layoutParams.apply { this.height = controls + edges.top }
        }
      }
      applyContentInsets(edges)
      insets
    }
    onViewCreated(savedPageState)
    visible {
      host.appearance.collect { colors ->
        paintWindow(windowSurface(colors))
        barSlot?.let { slot ->
          slot.setBackgroundColor(colors.brand)
          actionbar.paint(colors)
        }
        onPalette(colors)
      }
    }
  }

  protected open fun applyContentInsets(edges: Insets) {
    contentView.setPadding(edges.left, if (null == barSlot) { edges.top } else { 0 }, edges.right, edges.bottom)
  }

  // Full-screen pages can omit the slot and retain their own inset and menu handling.
  protected fun useActionbar(slot: FrameLayout, title: CharSequence? = null) {
    barSlot = slot
    val colors = repo.options.value.palette(host)
    slot.run {
      elevation = 3.dpf
      outlineProvider = null
      setBackgroundColor(colors.brand)
    }
    actionbar.let {
      it.title = title
      it.navigation(MenuDrawable.Icon.BACK, getString(R.string.back)) { onBackPressedDispatcher.onBackPressed() }
      it.paint(colors)
    }
  }

  protected open fun onViewCreated(savedInstanceState: Bundle?) {}
  protected open fun onViewDestroyed() {}

  final override fun onDestroy() {
    presenter.detach()
    onViewDestroyed()
    barSlot = null
  }

  protected fun visible(block: suspend CoroutineScope.() -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED, block)
    }
  }

  // The page ID survives recreation. Registration order is local to this instance of the page.
  fun <I, O> activityResult(contract: ActivityResultContract<I, O>, callback: (O) -> Unit): Lazy<ActivityResultLauncher<I>> {
    val slot = registrations.size
    val launcher = lazy(LazyThreadSafetyMode.NONE) {
      host.activityResultRegistry.register("$RESULT_KEY_PREFIX.$pageId.$slot", viewLifecycleOwner, contract) {
        if (!isFinishing && !isDestroyed) {
          callback(it)
        }
      }
    }
    registrations.add(launcher)
    return launcher
  }

  fun getString(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) { host.getString(id) } else { host.getString(id, *args) }

  protected fun getText(@StringRes id: Int) = host.getText(id)
  protected fun getColorStateList(@ColorRes id: Int) = host.getColorStateList(id)

  protected fun animationsEnabled() = !repo.options.value.flag(PreferenceKeys.E_INK) && ReaderMotion.enabled(host)

  fun presentActivity(activity: BaseActivity<*, *>, sharedKey: String? = null, animated: Boolean = true): Boolean {
    return isResumed && !isFinishing && navigator.presentActivity(activity, sharedKey, animated && animationsEnabled())
  }

  fun replaceActivity(activity: BaseActivity<*, *>, animated: Boolean = true): Boolean {
    if (!isResumed || isFinishing) {
      return false
    }
    closing = true
    closing = navigator.replaceActivity(activity, animated && animationsEnabled())
    return closing
  }

  fun finish(result: Bundle? = null, animated: Boolean = true) {
    if (isFinishing || isDestroyed) {
      return
    }
    closing = true
    if (isResumed && !dispatchingLifecycle) {
      pop(result, animated)
      return
    }
    // A missing book or an interrupted opening can finish during attach, pause or resume.
    // Let KTV finish synchronizing both lifecycle owners before mutating the stack.
    viewLifecycleOwner.lifecycleScope.launch {
      do {
        viewLifecycleOwner.lifecycle.currentStateFlow.first { Lifecycle.State.RESUMED == it }
        yield()
      } while (!isResumed)
      pop(result, animated)
    }
  }

  private fun pop(result: Bundle?, animated: Boolean) {
    closing = navigator.pop(result, animated && animationsEnabled())
  }

  final override fun onBackPressed(): Boolean {
    if (closing) {
      return true
    }
    if (onBackPressedDispatcher.hasEnabledCallbacks()) {
      onBackPressedDispatcher.onBackPressed()
      return true
    }
    pop(null, true)
    return closing
  }

  open fun dispatchKeyEvent(event: KeyEvent): Boolean = false
  open fun dispatchTouchEvent(event: MotionEvent): Boolean = false

  override fun onResume() {
    host.restoreSystemBars()
    paintWindow(windowSurface(repo.options.value.palette(host)))
  }

  override fun onPause() {
    WindowCompat.getInsetsController(window, contentView).hide(WindowInsetsCompat.Type.ime())
    contentView.clearFocus()
  }

  protected open fun windowSurface(colors: Palette) = colors.brand

  protected open fun legacyNavigationColor(surface: Int, darkIcons: Boolean) = if (darkIcons) { Color.BLACK } else { surface }

  @Suppress("DEPRECATION")
  protected fun paintWindow(surface: Int) {
    contentView.setBackgroundColor(surface)
    // Both pages can be STARTED while sliding, only the top page owns the shared window.
    if (!isResumed) {
      return
    }
    val darkIcons = Color.BLACK == Palette.onSwatch(surface)
    WindowCompat.getInsetsController(window, contentView).let {
      it.isAppearanceLightStatusBars = darkIcons
      if (Build.VERSION_CODES.O <= Build.VERSION.SDK_INT) {
        it.isAppearanceLightNavigationBars = darkIcons
      } else {
        window.navigationBarColor = legacyNavigationColor(surface, darkIcons)
      }
    }
  }

  protected open fun onPalette(colors: Palette) {}
}

private fun ActionbarState.paint(colors: Palette) {
  animated = !colors.eink
  this.colors(colors.brand, colors.onBrand, colors.action, colors.onAction)
}
