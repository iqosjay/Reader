package com.roy.android.reader.modules.statistics

import android.view.LayoutInflater
import android.view.ViewGroup
import com.roy.android.reader.R
import com.roy.android.reader.databinding.RowStatsBinding
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.round
import kotlinx.coroutines.CoroutineScope

class StatisticsAdapter(scope: CoroutineScope) : RowAdapter(scope, { _, _ -> }) {
  override fun getItemViewType(position: Int) = if ("#hero" == item(position).key) R.layout.row_stats else R.layout.row_item

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    return if (R.layout.row_stats == viewType) {
      Holder(RowStatsBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    } else {
      super.onCreateViewHolder(parent, viewType)
    }
  }

  override fun bind(holder: Holder, row: Row) {
    val views = holder.views
    if (views is RowStatsBinding) {
      views.run {
        root.round(palette.brand, 12)
        eyebrow.showLabel(row.icon, palette.onBrand)
        headline.showLabel(row.title, palette.onBrand)
        action.let {
          it.round(palette.action, 20)
          it.showLabel(row.detail, palette.onAction)
        }
      }
    } else {
      super.bind(holder, row)
    }
  }
}
