package com.roy.android.reader.modules.statistics

import androidx.lifecycle.lifecycleScope
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.RowsActivity

class StatisticsActivity : RowsActivity<StatisticsViewModel>() {
  override val modelClass = StatisticsViewModel::class.java
  override val heading = R.string.stats
  override fun createAdapter() = StatisticsAdapter(viewLifecycleOwner.lifecycleScope)
}
