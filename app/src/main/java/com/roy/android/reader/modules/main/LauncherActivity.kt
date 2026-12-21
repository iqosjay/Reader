package com.roy.android.reader.modules.main

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.roy.android.reader.App
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.repo
import java.util.UUID
import lib.roy.android.ktv.navigation.VirtualActivityStack
import lib.roy.android.ktv.widget.ActivityLayout

class LauncherActivity : AppCompatActivity() {
  private lateinit var activities: ActivityLayout
  private lateinit var stack: VirtualActivityStack
  private lateinit var session: String
  internal val current: BaseActivity<*, *>?
    get() = if (::activities.isInitialized) { activities.currentActivity as? BaseActivity<*, *> } else { null }

  private var navigationColor = 0
  private var enforceContrast = false

  @Suppress("DEPRECATION")
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    activities = ActivityLayout(this).apply { this.id = R.id.activities }
    val stage = FrameLayout(this)
    stage.addView(activities, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
    activities.transitionListener = ActionbarHost(stage)
    setContentView(stage)
    repo.syncLanguage(this)
    // Each virtual root handles its own insets, including full-bleed book pages.
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      enforceContrast = window.isNavigationBarContrastEnforced
    } else {
      navigationColor = window.navigationBarColor
    }
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
      override fun handleOnBackPressed() {
        if (activities.onBackPressed()) {
          return
        }
        // Let Android decide whether Back on the launcher should background the task.
        isEnabled = false
        try {
          onBackPressedDispatcher.onBackPressed()
        } finally {
          isEnabled = true
        }
      }
    })
    session = savedInstanceState?.getString(SESSION) ?: UUID.randomUUID().toString()
    stack = (application as App).takeStack(session) ?: VirtualActivityStack()
    activities.bind(this, stack, MainActivity(), ReaderRoutes, savedInstanceState?.getBundle(STACK))
    if (null == savedInstanceState) {
      deliver(intent)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    deliver(intent)
  }

  private fun deliver(intent: Intent) {
    if (!intent.hasExtra(EXTRA_RESUME) && intent.action !in listOf(Intent.ACTION_VIEW, Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
      return
    }
    activities.popToRoot(animated = false)
    (current as? MainActivity)?.onNewIntent(intent)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.let {
      it.putString(SESSION, session)
      it.putBundle(STACK, activities.saveState())
    }
    super.onSaveInstanceState(outState)
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    return (current?.dispatchKeyEvent(event) ?: false) || super.dispatchKeyEvent(event)
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    return (current?.dispatchTouchEvent(event) ?: false) || super.dispatchTouchEvent(event)
  }

  @Suppress("DEPRECATION")
  internal fun restoreSystemBars() {
    WindowCompat.getInsetsController(window, activities).run {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
      show(WindowInsetsCompat.Type.systemBars())
    }
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      window.isNavigationBarContrastEnforced = enforceContrast
    } else {
      window.navigationBarColor = navigationColor
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    // ActivityLayout has detached all pages before the stack changes owners.
    if (isChangingConfigurations && !isFinishing) {
      (application as App).retainStack(session, stack)
    } else {
      stack.close()
    }
  }

  companion object {
    internal const val EXTRA_RESUME = "resume"
    private const val STACK = "reader.pages"
    private const val SESSION = "reader.session"
  }
}
