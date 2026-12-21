package com.roy.android.reader.modules.main

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import com.roy.android.reader.R
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.databinding.ActivityLauncherBinding
import com.roy.android.reader.modules.about.AboutActivity
import com.roy.android.reader.modules.about.LicenseDetailActivity
import com.roy.android.reader.modules.about.LicensesActivity
import com.roy.android.reader.modules.detail.BookDetailActivity
import com.roy.android.reader.modules.groups.GroupsActivity
import com.roy.android.reader.modules.history.HistoryActivity
import com.roy.android.reader.modules.importing.ImportActivity
import com.roy.android.reader.modules.library.ArchiveActivity
import com.roy.android.reader.modules.library.GroupBooksActivity
import com.roy.android.reader.modules.notes.NotesActivity
import com.roy.android.reader.modules.reading.ContentsActivity
import com.roy.android.reader.modules.reading.ReadingActivity
import com.roy.android.reader.modules.reading.SearchActivity
import com.roy.android.reader.modules.scanner.ScannerActivity
import com.roy.android.reader.modules.settings.FontActivity
import com.roy.android.reader.modules.settings.ReadingSettingsActivity
import com.roy.android.reader.modules.settings.SettingsActivity
import com.roy.android.reader.modules.statistics.StatisticsActivity
import com.roy.android.reader.modules.theme.ThemeActivity
import com.roy.android.reader.modules.transfer.TransferActivity
import com.roy.android.reader.repo
import lib.roy.ktv.navigation.ActivityClass
import lib.roy.ktv.navigation.VirtualActivityStack
import com.roy.android.reader.common.BaseActivity as AndroidActivity

class LauncherActivity : AndroidActivity<BaseViewModel, ActivityLauncherBinding>() {
  override val layout = R.layout.activity_launcher
  override val model = BaseViewModel::class.java

  internal val current get() = binding.activities.currentActivity as? BaseActivity<*, *>
  private var navigationColor = 0
  private var enforceContrast = false

  @Suppress("DEPRECATION")
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    repo.syncLanguage(this)
    // Each virtual root handles its own insets, including full-bleed book pages.
    ViewCompat.setOnApplyWindowInsetsListener(binding.root, null)
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      enforceContrast = window.isNavigationBarContrastEnforced
    } else {
      navigationColor = window.navigationBarColor
    }
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
      override fun handleOnBackPressed() {
        if (binding.activities.onBackPressed()) {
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
    val stack = ViewModelProvider(this)[VirtualActivityStack::class.java]
    val root = MainActivity::class.java
    stack.restoreState(savedInstanceState?.getBundle(STACK), root, pages.keys)
    binding.activities.bind(this, stack, root) { type ->
      pages.getValue(type).invoke().also { it.host = this }
    }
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
    if (!intent.hasExtra("resume") && intent.action !in listOf(Intent.ACTION_VIEW, Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
      return
    }
    binding.activities.popTo(MainActivity::class.java, animated = false)
    (current as? MainActivity)?.onNewIntent(intent)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.putBundle(STACK, binding.activities.saveState())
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
    WindowCompat.getInsetsController(window, binding.root).run {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
      show(WindowInsetsCompat.Type.systemBars())
    }
    if (Build.VERSION_CODES.Q <= Build.VERSION.SDK_INT) {
      window.isNavigationBarContrastEnforced = enforceContrast
    } else {
      window.navigationBarColor = navigationColor
    }
  }

  private companion object {
    const val STACK = "reader.pages"

    // Only registered pages can be restored, and every attachment gets a fresh instance.
    val pages = mapOf<ActivityClass, () -> BaseActivity<*, *>>(
      AboutActivity::class.java to ::AboutActivity,
      LicenseDetailActivity::class.java to ::LicenseDetailActivity,
      LicensesActivity::class.java to ::LicensesActivity,
      BookDetailActivity::class.java to ::BookDetailActivity,
      GroupsActivity::class.java to ::GroupsActivity,
      HistoryActivity::class.java to ::HistoryActivity,
      ImportActivity::class.java to ::ImportActivity,
      ArchiveActivity::class.java to ::ArchiveActivity,
      GroupBooksActivity::class.java to ::GroupBooksActivity,
      MainActivity::class.java to ::MainActivity,
      NotesActivity::class.java to ::NotesActivity,
      ContentsActivity::class.java to ::ContentsActivity,
      ReadingActivity::class.java to ::ReadingActivity,
      SearchActivity::class.java to ::SearchActivity,
      ScannerActivity::class.java to ::ScannerActivity,
      FontActivity::class.java to ::FontActivity,
      ReadingSettingsActivity::class.java to ::ReadingSettingsActivity,
      SettingsActivity::class.java to ::SettingsActivity,
      StatisticsActivity::class.java to ::StatisticsActivity,
      ThemeActivity::class.java to ::ThemeActivity,
      TransferActivity::class.java to ::TransferActivity
    )
  }
}
