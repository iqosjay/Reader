package com.roy.android.reader.modules.reading

import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.modules.library.bookArgs
import com.roy.android.reader.parser.Position

fun BaseActivity<*, *>.openPosition(id: String, chapter: Int, offset: Int) {
  when {
    args.getBoolean(PageArgs.FROM_READER) -> finish(bookArgs(id, chapter).apply { this.putInt(PageArgs.OFFSET, offset) })
    this is LocationsActivity<*>          -> replaceActivity(ReadingActivity(id).apply { this.initialPosition = Position(chapter, offset) })
    else                                  -> presentActivity(ReadingActivity(id).apply { this.initialPosition = Position(chapter, offset) })
  }
}
