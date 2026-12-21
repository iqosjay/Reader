package com.roy.android.reader.base

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.ColorRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.databinding.DataBindingUtil
import androidx.databinding.ViewDataBinding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.common.widgets.Actionbar
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.settings.palette
import com.roy.android.reader.reader.ReaderMotion
import com.roy.android.reader.repo
import com.roy.android.reader.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import lib.roy.ktv.base.VirtualActivity
import lib.roy.ktv.navigation.ActivityClass

abstract class BaseActivity<VM : BaseViewModel, Binding : ViewDataBinding> : VirtualActivity() {
  @get:LayoutRes
  protected abstract val layoutId: Int
  protected abstract val modelClass: Class<VM>
  protected val viewModel: VM by lazy(LazyThreadSafetyMode.NONE) { ViewModelProvider(this)[modelClass] }
  private var currentBinding: Binding? = null
  protected val binding: Binding get() = checkNotNull(currentBinding)

  lateinit var host: LauncherActivity
    internal set
  val context: Context get() = host
  val repo get() = host.repo
  val args get() = input as? Bundle ?: Bundle.EMPTY
  val window get() = host.window
  val isDestroyed get() = Lifecycle.State.DESTROYED == lifecycle.currentState || host.isDestroyed
  val isFinishing get() = closing || host.isFinishing
  val onBackPressedDispatcher = OnBackPressedDispatcher(Runnable { finish() })
  private var closing = false
  private val registrations = mutableListOf<Lazy<*>>()

  final override fun onCreateView(inflater: LayoutInflater, parent: ViewGroup): View {
    currentBinding = DataBindingUtil.inflate(inflater, layoutId, parent, false)
    return binding.root
  }

  final override fun onInitialize() {
    binding.lifecycleOwner = viewLifecycleOwner
    // Register before STARTED, including on recreation when a picker is already open.
    registrations.forEach { it.value }
    registrations.clear()
    ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
      val edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
      view.setPadding(edges.left, edges.top, edges.right, edges.bottom)
      insets
    }
    onPageCreated(savedPageState)
    binding.executePendingBindings()
    visible {
      repo.options.map { it.palette(host) }
        .distinctUntilChanged { a, b -> a.primary == b.primary && a.accent == b.accent && a.dark == b.dark && a.eink == b.eink }
        .collect { colors ->
          paintWindow(windowSurface(colors))
          onPalette(colors)
        }
    }
  }

  protected open fun onPageCreated(savedInstanceState: Bundle?) {}
  protected open fun onPageDestroyed() {}

  final override fun onDestroy() {
    try {
      onPageDestroyed()
    } finally {
      binding.unbind()
      currentBinding = null
    }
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
      host.activityResultRegistry.register("reader.$pageId.$slot", viewLifecycleOwner, contract) {
        if (!isFinishing && !isDestroyed) {
          callback(it)
        }
      }
    }
    registrations.add(launcher)
    return launcher
  }

  fun getString(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) host.getString(id) else host.getString(id, *args)

  protected fun getText(@StringRes id: Int) = host.getText(id)
  protected fun getColorStateList(@ColorRes id: Int) = host.getColorStateList(id)

  private fun animationsEnabled() = !repo.options.value.flag("eink") && ReaderMotion.enabled(host)

  fun push(type: ActivityClass, args: Bundle = Bundle.EMPTY, sharedKey: String? = null, animated: Boolean = true): Boolean {
    return isResumed && !isFinishing && navigator.push(type, sharedKey, args, animated && animationsEnabled())
  }

  fun replace(type: ActivityClass, args: Bundle): Boolean {
    if (!isResumed || isFinishing) {
      return false
    }
    closing = true
    closing = navigator.replace(type, args, animationsEnabled())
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
    WindowCompat.getInsetsController(window, binding.root).hide(WindowInsetsCompat.Type.ime())
    binding.root.clearFocus()
  }

  protected open fun windowSurface(colors: Palette) = colors.brand

  protected open fun legacyNavigationColor(surface: Int, darkIcons: Boolean) = if (darkIcons) Color.BLACK else surface

  @Suppress("DEPRECATION")
  protected fun paintWindow(surface: Int) {
    binding.root.setBackgroundColor(surface)
    // Both pages can be STARTED while sliding, only the top page owns the shared window.
    if (!isResumed) {
      return
    }
    val darkIcons = Color.BLACK == Palette.onSwatch(surface)
    WindowCompat.getInsetsController(window, binding.root).let {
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

fun Actionbar.paint(colors: Palette) {
  animated = !colors.eink
  this.colors(colors.brand, colors.onBrand, colors.action, colors.onAction)
}
