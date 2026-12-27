package com.roy.android.reader.modules.statistics

import android.view.ViewGroup
import com.roy.android.reader.modules.library.Row
import com.roy.android.reader.modules.library.RowAdapter
import com.roy.android.reader.modules.library.round

class StatisticsAdapter : RowAdapter() {
  override fun getItemViewType(position: Int) = if (StatisticsRowKeys.SUMMARY == item(position).key) { STATS } else { 0 }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
    return if (STATS == viewType) {
      Holder(StatisticsRowView(parent.context))
    } else {
      super.onCreateViewHolder(parent, viewType)
    }
  }

  override fun bind(holder: Holder, row: Row) {
    val views = holder.itemView
    if (views is StatisticsRowView) {
      views.run {
        round(palette.primaryContainer, 20)
        eyebrow.showLabel(row.icon, palette.onPrimaryContainer)
        headline.showLabel(row.title, palette.onPrimaryContainer)
        action.let {
          it.round(palette.action, 20)
          it.showLabel(row.detail, palette.onAction)
        }
      }
    } else {
      super.bind(holder, row)
    }
  }

  private companion object {
    const val STATS = 1
  }
}
