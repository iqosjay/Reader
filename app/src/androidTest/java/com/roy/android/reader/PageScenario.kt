package com.roy.android.reader

import android.os.Bundle
import androidx.test.core.app.ActivityScenario
import com.roy.android.reader.modules.main.LauncherActivity
import lib.roy.ktv.navigation.ActivityClass

internal fun launchPage(type: ActivityClass, args: Bundle = Bundle.EMPTY): ActivityScenario<LauncherActivity> {
  val scenario = ActivityScenario.launch(LauncherActivity::class.java)
  try {
    scenario.onActivity { host ->
      check(requireNotNull(host.current).push(type, args, animated = false))
    }
    return scenario
  } catch (x: Throwable) {
    scenario.close()
    throw x
  }
}
