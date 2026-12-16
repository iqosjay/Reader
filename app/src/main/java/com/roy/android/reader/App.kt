package com.roy.android.reader

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.roy.android.reader.data.Repository

val Context.repo: Repository get() = (applicationContext as App).repository

class App : Application() {
  lateinit var repository: Repository
    private set

  override fun onCreate() {
    super.onCreate()
    System.loadLibrary("reader")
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
