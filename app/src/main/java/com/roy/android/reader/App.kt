package com.roy.android.reader

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.roy.android.reader.common.util.MyLogger
import com.roy.android.reader.data.Repository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val Context.repo: Repository get() = (applicationContext as App).repository

class App : Application() {
  lateinit var repository: Repository
    private set

  override fun onCreate() {
    super.onCreate()
    System.loadLibrary("reader")
    MyLogger.initialize()
    repository = Repository(this)
    repository.scope.launch {
      repository.options.map { it.number("night") }.distinctUntilChanged().collect { night ->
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
