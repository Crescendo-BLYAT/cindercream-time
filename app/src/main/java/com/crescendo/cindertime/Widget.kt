package com.crescendo.cindertime

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** A small copy of the deck on the home screen: station, play/pause and next. */
class RadioWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Radio.load(context.radioStore())
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }
}

private fun views(context: Context) = RemoteViews(context.packageName, R.layout.widget).apply {
    fun service(act: String) = PendingIntent.getForegroundService(context, act.hashCode(), Intent(context, RadioService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE)
    val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    setTextViewText(R.id.station, Stations[Radio.station].second)
    setImageViewResource(R.id.play, if (Radio.playing) R.drawable.ic_pause else R.drawable.ic_play)
    setContentDescription(R.id.play, if (Radio.playing) "Pause" else "Play")
    setImageViewResource(R.id.valve, if (Radio.playing) R.drawable.widget_valve_on else R.drawable.widget_valve_off)
    setOnClickPendingIntent(R.id.play, service(TOGGLE))
    setOnClickPendingIntent(R.id.next, service(NEXT))
    setOnClickPendingIntent(R.id.root, open)
}

fun refreshWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, RadioWidget::class.java))
    if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
}
