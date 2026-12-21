package com.roy.android.reader.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.roy.android.reader.R
import com.roy.android.reader.modules.statistics.today
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.repo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReaderWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val pending = goAsync()
    context.repo.scope.launch {
      try {
        update(context)
      } finally {
        pending.finish()
      }
    }
  }

  companion object {
    suspend fun update(context: Context) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, ReaderWidget::class.java))
      if (ids.isEmpty()) {
        return
      }
      val recent = context.repo.db.library().first().firstOrNull { !it.archived && 0 < it.updated }
      val minutes = (context.repo.db.history().first().find { today() == it.day }?.seconds ?: 0L) / 60
      val intent = Intent(context, LauncherActivity::class.java).putExtra(LauncherActivity.EXTRA_RESUME, recent?.id)
      val action = PendingIntent.getActivity(context, 19, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      val strings = context.repo.strings
      val resumeLabel = if (null == recent) {
        strings.getString(R.string.widget_arrow)
      } else {
        strings.getString(R.string.widget_resume, recent.progress)
      }
      val views = RemoteViews(context.packageName, R.layout.reader_widget).apply {
        this.setTextViewText(R.id.today, strings.getString(R.string.widget_today, minutes))
        this.setTextViewText(R.id.recent, recent?.title ?: strings.getString(R.string.shelf))
        this.setTextViewText(R.id.resume, resumeLabel)
        this.setOnClickPendingIntent(R.id.widget, action)
      }
      manager.updateAppWidget(ids, views)
    }
  }
}
