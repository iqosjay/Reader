package com.roy.android.reader.modules.settings

// Settings that persist a value use their PreferenceKeys entry as the row ID.
internal object SettingsRowKeys {
  const val GENERAL_HEADER = "#general"
  const val APPEARANCE = "appearance"
  const val RESET_THEME = "resetTheme"
  const val LANGUAGE = "language"
  const val READING_HEADER = "#reading"
  const val READING = "reading"
  const val DATA_HEADER = "#data"
  const val IMPORT = "import"
  const val ARCHIVE = "archive"
  const val BACKUP = "save"
  const val RESTORE = "restore"

  const val DISPLAY_HEADER = "#display"
  const val TYPE_HEADER = "#type"
  const val COLOR_HEADER = "#color"
  const val SOUND_HEADER = "#sound"
  const val PAPER_COLORS = "paperColors"

  const val SYSTEM_FONT = "system"
  const val IMPORTED_FONT = "imported"
}
