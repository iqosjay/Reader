package com.roy.android.reader.modules.library

import android.os.Bundle
import com.roy.android.reader.common.BaseViewModel
import com.roy.android.reader.data.Repository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

abstract class ListViewModel : BaseViewModel() {
  val title = MutableStateFlow("")
  val query = MutableStateFlow("")
  abstract fun rows(repo: Repository, args: Bundle): Flow<List<Row>>
}
