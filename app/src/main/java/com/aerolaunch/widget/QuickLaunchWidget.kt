package com.aerolaunch.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.aerolaunch.MainActivity
import com.aerolaunch.R
import com.aerolaunch.data.ProfileStore

/**
 * Виджет быстрого запуска на домашнем экране: одна кнопка — и профиль,
 * выбранный в Настройках, стартует (консоль или игровое окно).
 */
class QuickLaunchWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val store = ProfileStore(context)
        val settings = store.loadSettings()
        val profile = store.loadProfiles().firstOrNull { it.id == settings.defaultProfileId }

        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_quick_launch)
            views.setTextViewText(
                R.id.widget_profile,
                profile?.name ?: context.getString(R.string.widget_no_profile)
            )

            val intent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_LAUNCH
                putExtra(MainActivity.EXTRA_PROFILE_ID, profile?.id ?: "")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {

        /** Просит все виджеты перерисоваться (после смены профиля по умолчанию). */
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, QuickLaunchWidget::class.java)
            )
            if (ids.isEmpty()) return
            val intent = Intent(context, QuickLaunchWidget::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
