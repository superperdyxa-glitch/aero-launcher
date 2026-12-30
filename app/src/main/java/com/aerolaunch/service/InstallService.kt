package com.aerolaunch.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aerolaunch.MainActivity
import com.aerolaunch.R

/**
 * Сервис уведомлений для длительных установок: показывает прогресс в шторке
 * и удерживает процесс, пока идёт загрузка (Java, рантайм, сборки, моды).
 */
class InstallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }

        val text = intent?.getStringExtra(EXTRA_TEXT) ?: getString(R.string.service_default_text)
        val done = intent?.getLongExtra(EXTRA_DONE, -1L) ?: -1L
        val total = intent?.getLongExtra(EXTRA_TOTAL, -1L) ?: -1L
        startForeground(NOTIFICATION_ID, buildNotification(text, done, total))
        return START_NOT_STICKY
    }

    private fun buildNotification(text: String, done: Long, total: Long): Notification {
        val builder = NotificationCompat.Builder(this, ensureChannel())
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.service_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)

        when {
            done >= 0 && total > 0 -> builder.setProgress(
                total.toInt().coerceAtMost(Int.MAX_VALUE),
                done.toInt().coerceAtMost(Int.MAX_VALUE),
                false
            )

            done >= 0 -> builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun ensureChannel(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.service_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        return CHANNEL_ID
    }

    companion object {
        const val CHANNEL_ID = "aerolaunch_installs"
        const val NOTIFICATION_ID = 42
        private const val DONE_NOTIFICATION_ID = 43
        const val ACTION_STOP = "com.aerolaunch.action.INSTALL_STOP"
        const val EXTRA_TEXT = "text"
        const val EXTRA_DONE = "done"
        const val EXTRA_TOTAL = "total"

        /** Обновляет уведомление (и стартует сервис, если он ещё не запущен). */
        fun notifyProgress(context: Context, text: String, done: Long, total: Long) {
            val intent = Intent(context, InstallService::class.java)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_DONE, done)
                .putExtra(EXTRA_TOTAL, total)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** Скрывает уведомление и останавливает сервис. */
        fun stop(context: Context) {
            val intent = Intent(context, InstallService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }

        /** Показывает уведомление о завершении установки. */
        fun notifyDone(context: Context, text: String) {
            runCatching {
                val manager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    manager.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            context.getString(R.string.service_channel),
                            NotificationManager.IMPORTANCE_LOW
                        )
                    )
                }
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    0,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText(text)
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build()
                manager.notify(DONE_NOTIFICATION_ID, notification)
            }
        }
    }
}
