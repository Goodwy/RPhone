package dev.goodwy.rphone.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import dev.goodwy.rphone.MainActivity
import dev.goodwy.rphone.R

class RecentCallsWidgetProvider : AppWidgetProvider() {

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, RecentCallsWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                val provider = RecentCallsWidgetProvider()
                provider.onUpdate(context, manager, ids)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_recent_calls)

        // Tapping header opens the app
        val openAppPi = PendingIntent.getActivity(
            context,
            widgetId * 10,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btn_open_app, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_root, openAppPi)

        // RemoteViews adapter - unique data URI per widget
        val serviceIntent = Intent(context, RecentCallsWidgetService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            data = Uri.fromParts("widget", widgetId.toString(), null)
        }
        views.setRemoteAdapter(R.id.widget_call_list, serviceIntent)

        // Template PendingIntent launches MainActivity directly with ACTION_DIAL
        // so tapping a row complies with Android 12+ Background Activity Launch restrictions.
        val dialTemplatePi = PendingIntent.getActivity(
            context,
            widgetId * 10 + 1,
            Intent(Intent.ACTION_DIAL).apply {
                setPackage(context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        views.setPendingIntentTemplate(R.id.widget_call_list, dialTemplatePi)

        appWidgetManager.updateAppWidget(widgetId, views)
        appWidgetManager.notifyAppWidgetViewDataChanged(widgetId, R.id.widget_call_list)
    }
}
