package com.roy.android.reader

import androidx.test.core.app.ActivityScenario
import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.modules.main.LauncherActivity

internal fun launchPage(page: BaseActivity<*, *>): ActivityScenario<LauncherActivity> {
  val scenario = ActivityScenario.launch(LauncherActivity::class.java)
  try {
    scenario.onActivity { host ->
      check(requireNotNull(host.current).presentActivity(page, animated = false))
    }
    return scenario
  } catch (x: Throwable) {
    scenario.close()
    throw x
  }
}
