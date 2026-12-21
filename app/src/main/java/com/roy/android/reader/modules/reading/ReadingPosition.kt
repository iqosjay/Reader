package com.roy.android.reader.modules.reading

import com.roy.android.reader.base.BaseActivity
import com.roy.android.reader.modules.library.bookArgs

fun BaseActivity<*, *>.openPosition(id: String, chapter: Int, offset: Int) {
  val position = bookArgs(id, chapter).apply { this.putInt("offset", offset) }
  when {
    args.getBoolean("fromReader") -> finish(position)
    this is LocationsActivity<*>  -> replace(ReadingActivity::class.java, position)
    else                          -> push(ReadingActivity::class.java, position)
  }
}
