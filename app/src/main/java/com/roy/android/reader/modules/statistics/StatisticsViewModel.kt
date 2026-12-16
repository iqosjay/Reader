package com.roy.android.reader.modules.statistics

import android.content.Context
import android.os.Bundle
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Daily
import com.roy.android.reader.modules.library.ListViewModel
import com.roy.android.reader.modules.library.Row
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.combine

fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())

class StatisticsViewModel : ListViewModel() {
  override fun rows(repo: Repository, args: Bundle) = combine(repo.days, repo.books) { days, books ->
    statistics(repo.strings, days, books.filterNot { it.archived })
  }

  private fun statistics(context: Context, days: List<Daily>, books: List<Book>) = buildList {
    val date = today()
    val current = days.firstOrNull { date == it.day }
    add(Row("#hero", context.getString(R.string.unit_minutes, (current?.seconds ?: 0) / 60), context.getString(R.string.stats_total, days.size, books.count { 0 < it.updated }), context.getString(R.string.today)))
    add(Row("#year", context.getString(R.string.annual_report)))
    for ((year, records) in days.groupBy { it.day.take(4) }) {
      add(Row("#year:$year", context.getString(R.string.stats_year, year, records.size), context.getString(R.string.stats_year_summary, records.sumOf { it.seconds } / 60, records.sumOf { it.characters })))
    }
    add(Row("#day", context.getString(R.string.daily)))
    for (day in days) {
      add(Row("#day:${day.day}", day.day, context.getString(R.string.stats_daily, day.seconds / 60, day.seconds % 60, day.characters)))
    }
  }
}
