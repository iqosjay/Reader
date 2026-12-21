package com.roy.android.reader.modules.library

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.util.confirm
import com.roy.android.reader.util.input

internal fun bookArgs(id: String, chapter: Int? = null) = Bundle().apply {
  this.putString(PageArgs.BOOK, id)
  if (null != chapter) {
    this.putInt(PageArgs.CHAPTER, chapter)
  }
}

internal suspend fun AppCompatActivity.groupName(name: String) = input(getString(R.string.group_name), name)

internal suspend fun AppCompatActivity.confirmDeletion(count: Int) = confirm(getString(R.string.delete_count, count), getString(R.string.delete_confirm))
