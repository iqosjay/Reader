package com.roy.android.reader.modules.reading

import com.roy.android.reader.base.IBaseView
import com.roy.android.reader.database.Options
import com.roy.android.reader.modules.reading.catalog.CatalogRow
import com.roy.android.reader.parser.Novel
import com.roy.android.reader.parser.Position
import com.roy.android.reader.reader.Mode
import com.roy.android.reader.reader.ReadingStyle

interface ReadingContract {
  interface IView : IBaseView {
    fun showPage(novel: Novel, config: PageConfig)
    fun showOptions(options: Options, style: ReadingStyle)
    fun showControls(state: ReadingControls)
    fun showBookmarks(positions: List<Position>)
    fun showHeading(title: String)
    fun moveTo(position: Position)
    fun showSpeech(active: Boolean)
    fun showCatalog(title: String, chapters: List<CatalogRow>, current: Int)
    fun showCatalogMarks(bookmarks: List<CatalogRow>, thoughts: List<CatalogRow>)
    fun showCatalogError()
    fun onReadingTick(refreshBattery: Boolean)
    fun onOpenFailed()
  }

  interface ISettings {
    fun resize(delta: Int)
    fun chooseSpacing(leading: Int, paragraph: Int, letter: Int)
    fun choosePaper(index: Int)
    fun chooseMode(mode: Mode)
  }
}

data class PageConfig(val style: ReadingStyle, val fontRevision: String, val textureRevision: String) {
  fun sameTypesetting(other: PageConfig) = fontRevision == other.fontRevision && textureRevision == other.textureRevision &&
    style.copy(mode = other.style.mode) == other.style
}
