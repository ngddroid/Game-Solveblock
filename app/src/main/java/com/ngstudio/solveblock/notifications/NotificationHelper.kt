package com.ngstudio.solveblock.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ngstudio.solveblock.MainActivity
import com.ngstudio.solveblock.R
import java.util.concurrent.TimeUnit

/**
 * Manages notification channels, permission checks, immediate local/push notification rendering,
 * and WorkManager scheduling for daily local reminders.
 */
object NotificationHelper {
    const val CHANNEL_DAILY_REMINDERS = "daily_reminders"
    const val CHANNEL_PUSH = "push_notifications"

    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_HOME = "home"
    const val TAB_DAILY = "daily"
    const val TAB_SHOP = "shop"
    const val TAB_LEVELS = "levels"

    private const val DAILY_WORK_NAME = "solveblock_daily_reminder"
    private const val DAILY_NOTIFICATION_ID = 1001
    private const val TEST_NOTIFICATION_ID = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY_REMINDERS,
            context.getString(R.string.notification_channel_daily_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_daily_desc)
        }

        val pushChannel = NotificationChannel(
            CHANNEL_PUSH,
            context.getString(R.string.notification_channel_push_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_push_desc)
        }

        nm.createNotificationChannel(dailyChannel)
        nm.createNotificationChannel(pushChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun scheduleDailyReminder(context: Context, replaceExisting: Boolean = false) {
        val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(20, TimeUnit.HOURS)
            .build()
        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY_WORK_NAME, policy, request)
    }

    fun cancelDailyReminder(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY_WORK_NAME)
    }

    fun showDailyReminder(context: Context, title: String, body: String) {
        showNotification(
            context = context,
            channelId = CHANNEL_DAILY_REMINDERS,
            notificationId = DAILY_NOTIFICATION_ID,
            title = title,
            body = body,
            targetTab = TAB_DAILY,
            priority = NotificationCompat.PRIORITY_DEFAULT,
        )
    }

    fun showTestLocalNotification(context: Context) {
        showNotification(
            context = context,
            channelId = CHANNEL_DAILY_REMINDERS,
            notificationId = TEST_NOTIFICATION_ID,
            title = "Daily Challenge Ready!",
            body = "A fresh puzzle and bonus coins are waiting in Solve Block.",
            targetTab = TAB_DAILY,
            priority = NotificationCompat.PRIORITY_HIGH,
        )
    }

    fun showPushNotification(
        context: Context,
        title: String,
        body: String,
        targetTab: String? = null,
    ) {
        showNotification(
            context = context,
            channelId = CHANNEL_PUSH,
            notificationId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
            title = title,
            body = body,
            targetTab = targetTab ?: TAB_HOME,
            priority = NotificationCompat.PRIORITY_HIGH,
        )
    }

    private fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        targetTab: String,
        priority: Int,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, targetTab)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(priority)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently.
        }
    }
}
