package com.roy.android.reader.modules.statistics

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Daily
import com.roy.android.reader.modules.library.ListPresenter
import com.roy.android.reader.modules.library.Row
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.combine

private const val DAY_FORMAT = "yyyy-MM-dd"

internal object StatisticsRowKeys {
  const val SUMMARY = "#hero"
  const val YEAR = "#year"
  const val DAY = "#day"
}

fun today() = SimpleDateFormat(DAY_FORMAT, Locale.ROOT).format(Date())

class StatisticsPresenter : ListPresenter() {
  override fun rows(repo: Repository, args: Bundle) = combine(repo.days, repo.books) { days, books ->
    statistics(repo.strings, days, books.filterNot { it.archived })
  }

  private fun statistics(context: Context, days: List<Daily>, books: List<Book>) = buildList {
    val date = today()
    val current = days.firstOrNull { date == it.day }
    add(Row(StatisticsRowKeys.SUMMARY, context.getString(R.string.unit_minutes, (current?.seconds ?: 0) / 60), context.getString(R.string.stats_total, days.size, books.count { 0 < it.updated }), context.getString(R.string.today)))
    add(Row(StatisticsRowKeys.YEAR, context.getString(R.string.annual_report)))
    for ((year, records) in days.groupBy { it.day.take(4) }) {
      add(Row("${StatisticsRowKeys.YEAR}:$year", context.getString(R.string.stats_year, year, records.size), context.getString(R.string.stats_year_summary, records.sumOf { it.seconds } / 60, records.sumOf { it.characters })))
    }
    add(Row(StatisticsRowKeys.DAY, context.getString(R.string.daily)))
    for (day in days) {
      add(Row("${StatisticsRowKeys.DAY}:${day.day}", day.day, context.getString(R.string.stats_daily, day.seconds / 60, day.seconds % 60, day.characters)))
    }
  }
}
