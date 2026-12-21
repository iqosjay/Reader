package com.roy.android.reader.database

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private const val SETTINGS_STORE_NAME = "settings"
private val Context.settings by preferencesDataStore(SETTINGS_STORE_NAME)

data class Options(val values: Map<String, String> = emptyMap()) {
  fun text(key: String, default: String = "") = values[key] ?: default
  fun number(key: String, default: Int = 0) = values[key]?.toIntOrNull() ?: default
  fun flag(key: String, default: Boolean = false) = values[key]?.toBooleanStrictOrNull() ?: default

  fun change(key: String, value: Any) = Options(values + (key to value.toString()))
}

class Settings(private val context: Context) {
  val flow = context.settings.data.map { prefs ->
    Options(prefs.asMap().entries.associate { it.key.name to it.value.toString() })
  }

  suspend fun write(options: Options) {
    context.settings.edit { prefs ->
      prefs.clear()
      options.values.forEach { (key, value) -> prefs[stringPreferencesKey(key)] = value }
    }
  }
}
