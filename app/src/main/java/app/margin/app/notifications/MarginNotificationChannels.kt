package app.margin.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.margin.app.MainActivity
import app.margin.app.R

internal object MarginNotificationChannels {
    const val CHANNEL_MORNING_RECOVERY = "margin_morning_recovery"
    const val CHANNEL_BEDTIME_REMINDER = "margin_bedtime_reminder"
    const val NOTIFICATION_ID_MORNING = 1001
    const val NOTIFICATION_ID_BEDTIME = 1002

    fun ensureCreated(context: Context) {
        val systemManager = context.getSystemService(NotificationManager::class.java) ?: return
        val morning =
            NotificationChannel(
                CHANNEL_MORNING_RECOVERY,
                context.getString(R.string.notification_channel_morning_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_morning_desc)
            }
        val bedtime =
            NotificationChannel(
                CHANNEL_BEDTIME_REMINDER,
                context.getString(R.string.notification_channel_bedtime_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_bedtime_desc)
            }
        systemManager.createNotificationChannel(morning)
        systemManager.createNotificationChannel(bedtime)
    }

    fun canPost(context: Context): Boolean {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun mainActivityPendingIntent(
        context: Context,
        requestCode: Int,
    ): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
