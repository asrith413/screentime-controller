package com.screentime.controller.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.screentime.controller.App
import com.screentime.controller.MainActivity
import com.screentime.controller.R
import com.screentime.controller.app
import com.screentime.controller.data.limitStates
import com.screentime.controller.data.today
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.opensLeft
import com.screentime.controller.rules.part
import com.screentime.controller.rules.shareUsed
import com.screentime.controller.rules.timeLeftMs
import com.screentime.controller.ui.Dark
import com.screentime.controller.ui.Light
import com.screentime.controller.ui.leftText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Home screen widget: today's screen time, what is left, and the wave from the Today screen. */
class TideWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        draw(context)

    private fun draw(context: Context) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                update(context.app)
            } finally {
                result?.finish()
            }
        }
    }

    companion object {
        fun canPin(context: Context) = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        fun pin(context: Context) =
            AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, TideWidget::class.java), null, null)

        /** Redraws every copy on the home screen. Does nothing if there is none. */
        suspend fun update(app: App) {
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, TideWidget::class.java))
            if (ids.isEmpty()) return
            val data = load(app)
            for (id in ids) manager.updateAppWidget(id, views(app, sizesOf(manager.getAppWidgetOptions(id)), data))
        }

        internal suspend fun load(app: App): WidgetData {
            val day = today()
            val phone = if (app.phone.isGranted()) app.phone.days(1).last() else null
            val rows = limitStates(app.dao.rules().first(), app.dao.usageOn(day), phone, day)
                .filter { !it.limits.isEmpty && it.rule.id.part == null }
                .map {
                    val left = leftText(timeLeftMs(it.limits, it.usage), opensLeft(it.limits, it.usage))
                    WidgetData.Row(it.rule.label, if (it.blocked) "Done for today" else left, shareUsed(it.limits, it.usage))
                }.sortedByDescending { it.share }
            return WidgetData(phone?.totalMs, app.prefs.goalMinutes * MINUTE_MS, rows)
        }

        private fun sizesOf(options: Bundle): List<SizeF> {
            val listed = if (Build.VERSION.SDK_INT >= 33) options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java) else null
            if (!listed.isNullOrEmpty()) return listed.filter { it.width > 0 && it.height > 0 }.distinct().take(3)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 160
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 160
            return listOf(SizeF(width.toFloat(), height.toFloat()))
        }

        private fun views(app: App, sizes: List<SizeF>, data: WidgetData): RemoteViews = RemoteViews(
            sizes.associateWith { size ->
                RemoteViews(app.packageName, R.layout.widget).apply {
                    val light = Icon.createWithBitmap(drawWidget(app, size.width, size.height, data, Light))
                    val dark = Icon.createWithBitmap(drawWidget(app, size.width, size.height, data, Dark))
                    setIcon(R.id.art, "setImageIcon", light, dark)
                    setContentDescription(R.id.art, data.spoken)
                    setOnClickPendingIntent(
                        android.R.id.background,
                        PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
                    )
                }
            },
        )
    }
}
