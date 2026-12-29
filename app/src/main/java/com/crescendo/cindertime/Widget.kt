package com.crescendo.cindertime

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private const val TUNE = "com.crescendo.cindertime.TUNE"
private const val TIMER = "com.crescendo.cindertime.TIMER"

/** The radio on the home screen: its dial tunes, and its keys play, skip and set the sleep timer. */
class RadioWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Radio.load(context.radioStore())
        put(context, manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = onUpdate(context, manager, intArrayOf(id))

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != TUNE && intent.action != TIMER) return
        Radio.load(context.radioStore())
        if (intent.action == TIMER) Radio.nextSleep()
        else {
            Radio.station = intent.getIntExtra("station", Radio.station).coerceIn(Stations.indices)
            Radio.save()
            if (!Radio.playing) Radio.record = ""
        }
        if (!RadioService.refresh()) refreshWidgets(context)
    }
}

/** What can be touched on the dial. After Hours stands between its neighbours, so some have an area above and one below. */
private val Tuning = mapOf(
    R.id.tune_bossa to 1, R.id.tune_bossa_low to 1, R.id.tune_sax to 4, R.id.tune_sax_low to 4,
    R.id.tune_keys to 2, R.id.tune_keys_low to 2, R.id.tune_trio to 3, R.id.tune_rain to 0,
)

private fun views(context: Context, look: Look, picture: android.graphics.Bitmap, wide: Int, tall: Int) = RemoteViews(context.packageName, R.layout.widget).apply {
    setImageViewBitmap(R.id.picture, picture)
    setContentDescription(R.id.picture, "Cinder&Cream radio, ${Stations[look.station].second}, " + if (look.playing) "playing ${look.song}" else "off")
    // the picture keeps its shape, and the touch areas are kept to it
    val dp = context.resources.displayMetrics.density
    if (wide > 0 && tall > 0) {
        val fit = minOf(wide * dp / WIDGET_WIDE, tall * dp / WIDGET_TALL)
        val x = ((wide * dp - WIDGET_WIDE * fit) / 2).roundToInt()
        val y = ((tall * dp - WIDGET_TALL * fit) / 2).roundToInt()
        setViewPadding(R.id.touch, x, y, x, y)
    }
    fun service(act: String) = PendingIntent.getForegroundService(context, act.hashCode(), Intent(context, RadioService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE)
    setOnClickPendingIntent(R.id.play, service(TOGGLE))
    setContentDescription(R.id.play, if (look.playing) "Pause" else "Play")
    setOnClickPendingIntent(R.id.next, service(NEXT))
    setOnClickPendingIntent(R.id.sleep, PendingIntent.getBroadcast(context, 100, Intent(context, RadioWidget::class.java).setAction(TIMER), PendingIntent.FLAG_IMMUTABLE))
    setContentDescription(R.id.sleep, if (look.sleep == 0) "Sleep timer" else "Sleep timer, ${look.sleep} minutes")
    for ((view, station) in Tuning) setOnClickPendingIntent(
        view, PendingIntent.getBroadcast(context, station, Intent(context, RadioWidget::class.java).setAction(TUNE).putExtra("station", station), PendingIntent.FLAG_IMMUTABLE),
    )
    setOnClickPendingIntent(R.id.picture, PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
}

private fun put(context: Context, manager: AppWidgetManager, ids: IntArray) {
    if (ids.isEmpty()) return
    val look = lookNow()
    // a launcher refuses pictures much larger than its screen
    val picture = widgetPicture(context, look, context.resources.displayMetrics.run { minOf(widthPixels, heightPixels) }.coerceIn(320, WIDGET_WIDE))
    for (id in ids) {
        val size = manager.getAppWidgetOptions(id)
        fun dp(name: String) = size.getInt(name, 0)
        manager.updateAppWidget(
            id,
            RemoteViews(
                views(context, look, picture, dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
                views(context, look, picture, dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
            ),
        )
    }
}

private val artist = Executors.newSingleThreadExecutor()

/** Draws every widget again as the radio now stands. */
fun refreshWidgets(context: Context) {
    val app = context.applicationContext
    val manager = AppWidgetManager.getInstance(app)
    val ids = manager.getAppWidgetIds(ComponentName(app, RadioWidget::class.java))
    if (ids.isNotEmpty()) artist.execute { put(app, manager, ids) }
}

/** Runs [work] off the main thread, one piece at a time, with the widgets' drawing. */
fun draw(work: () -> Unit) = artist.execute(work)
