package com.roy.android.reader.modules.reading

import android.app.Activity
import android.content.Intent

fun Activity.openPosition(id: String, chapter: Int, offset: Int) {
  val result = intent.getBooleanExtra("fromReader", false)
  val target = if (result) Intent() else Intent(this, ReadingActivity::class.java)
  target.putExtra("book", id).putExtra("chapter", chapter).putExtra("offset", offset)
  if (result) {
    setResult(Activity.RESULT_OK, target)
    finish()
  } else {
    startActivity(target)
    if (this is ContentsActivity || this is SearchActivity) {
      finish()
    }
  }
}
