package com.roy.android.reader

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.roy.android.reader.common.util.MyLogger
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.PreferenceKeys
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import lib.roy.android.ktv.navigation.VirtualActivityStack

private const val NATIVE_LIBRARY = "reader"

val Context.repo: Repository get() = (applicationContext as App).repository

class App : Application() {
  lateinit var repository: Repository
    private set

  // There is one singleTask launcher. Only a matching replacement host may claim its stack.
  private var pending: Pair<String, VirtualActivityStack>? = null
  private var expiry: Job? = null

  internal fun takeStack(session: String): VirtualActivityStack? {
    val previous = pending ?: return null
    expiry?.cancel()
    expiry = null
    pending = null
    if (previous.first == session) {
      return previous.second
    }
    previous.second.close()
    return null
  }

  internal fun retainStack(session: String, stack: VirtualActivityStack) {
    expiry?.cancel()
    pending?.second?.close()
    val handoff = session to stack
    pending = handoff
    // Android may abandon a relaunch, for example if the task is removed during rotation.
    expiry = repository.scope.launch(Dispatchers.Main.immediate) {
      delay(30.seconds)
      if (pending === handoff) {
        pending = null
        expiry = null
        stack.close()
      }
    }
  }

  override fun onCreate() {
    super.onCreate()
    System.loadLibrary(NATIVE_LIBRARY)
    MyLogger.initialize()
    repository = Repository(this)
    repository.scope.launch {
      repository.options.map { it.number(PreferenceKeys.THEME_MODE) }.distinctUntilChanged().collect { night ->
        val mode = when (night) {
          1    -> AppCompatDelegate.MODE_NIGHT_NO
          2    -> AppCompatDelegate.MODE_NIGHT_YES
          else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
      }
    }
  }
}
