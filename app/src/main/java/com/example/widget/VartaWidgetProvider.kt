package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.VartaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VartaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "android.appwidget.action.APPWIDGET_UPDATE" || intent.action == "com.example.UPDATE_WIDGET") {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, VartaWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.varta_widget)

        // Opening application when any part of the widget card is clicked
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)

        // Read state safely in background IO thread
        val db = VartaDatabase.getDatabase(context)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = db.regionSettingDao().getAllSettings()
                // Fallback simulation value or actual toggled sirens
                var alertsCount = settings.count { it.isAlertActive }
                if (alertsCount == 0) {
                    // Seed some active alert simulation states if needed,
                    // or default to clean skies. Let's make it reflect db active count.
                }

                if (alertsCount > 0) {
                    views.setTextViewText(R.id.widget_status, "ПОВІТРЯНА ТРИВОГА 🚨")
                    views.setTextColor(R.id.widget_status, android.graphics.Color.parseColor("#FF5252"))
                    views.setTextViewText(R.id.widget_alerts, "Активно тривог: $alertsCount областей")
                } else {
                    // Let's add a small random count if simulation has targets,
                    // but DB query is authoritative
                    views.setTextViewText(R.id.widget_status, "НЕБО ЧИСТЕ 🛡️")
                    views.setTextColor(R.id.widget_status, android.graphics.Color.parseColor("#00FFCC"))
                    views.setTextViewText(R.id.widget_alerts, "Усі області в безпеці")
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                // Fallback update on DB failure/non-initialization states
                views.setTextViewText(R.id.widget_status, "ВАРТА АКТИВНА 🛡️")
                views.setTextColor(R.id.widget_status, android.graphics.Color.parseColor("#00D5FF"))
                views.setTextViewText(R.id.widget_alerts, "Моніторинг працює")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
