package com.agentshelf.app.data

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.agentshelf.app.MainActivity
import com.agentshelf.app.R

class ReminderScheduler(
    private val context: Context,
    private val keyValueStore: KeyValueStore,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    fun scheduledAt(appId: String, screenIndex: Int, componentIndex: Int): Long? {
        val key = reminderKey(appId, screenIndex, componentIndex)
        val saved = keyValueStore.getString(key)?.toLongOrNull() ?: return null
        val alarm = PendingIntent.getBroadcast(
            context, key.hashCode(), reminderIntent(appId, screenIndex, componentIndex, key, ""),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (alarm != null) return saved
        keyValueStore.remove(key)
        return null
    }

    fun schedule(
        appId: String,
        screenIndex: Int,
        componentIndex: Int,
        label: String,
        minutes: Int,
    ): Long {
        require(minutes in 1..10_080) { "Reminder delay must be between 1 minute and 7 days." }
        val key = reminderKey(appId, screenIndex, componentIndex)
        val manager = context.getSystemService(NotificationManager::class.java)
        check(manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        ) { "Allow AgentShelf reminders in Android notification settings." }
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        val intent = reminderIntent(appId, screenIndex, componentIndex, key, label)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        keyValueStore.putString(key, triggerAt.toString())
        return triggerAt
    }

    fun cancel(appId: String, screenIndex: Int, componentIndex: Int) {
        val key = reminderKey(appId, screenIndex, componentIndex)
        val intent = reminderIntent(appId, screenIndex, componentIndex, key, "")
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
        keyValueStore.remove(key)
    }

    private fun reminderIntent(
        appId: String,
        screenIndex: Int,
        componentIndex: Int,
        key: String,
        label: String,
    ): Intent = Intent(context, ReminderReceiver::class.java)
        .setAction(ACTION_PREFIX + key)
        .putExtra(EXTRA_APP_ID, appId)
        .putExtra(EXTRA_SCREEN_INDEX, screenIndex)
        .putExtra(EXTRA_COMPONENT_INDEX, componentIndex)
        .putExtra(EXTRA_LABEL, label)

    companion object {
        const val ACTION_PREFIX = "com.agentshelf.app.REMINDER."
        const val EXTRA_APP_ID = "reminder.appId"
        const val EXTRA_SCREEN_INDEX = "reminder.screenIndex"
        const val EXTRA_COMPONENT_INDEX = "reminder.componentIndex"
        const val EXTRA_LABEL = "reminder.label"
        const val CHANNEL_ID = "mini-app-reminders"

        fun reminderKey(appId: String, screenIndex: Int, componentIndex: Int): String =
            "reminder.$appId.$screenIndex.$componentIndex"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appId = intent.getStringExtra(ReminderScheduler.EXTRA_APP_ID) ?: return
        val screenIndex = intent.getIntExtra(ReminderScheduler.EXTRA_SCREEN_INDEX, -1)
        val componentIndex = intent.getIntExtra(ReminderScheduler.EXTRA_COMPONENT_INDEX, -1)
        val label = intent.getStringExtra(ReminderScheduler.EXTRA_LABEL)
            ?.takeIf { it.isNotBlank() }
            ?: "A saved mini app has a reminder."
        if (screenIndex >= 0 && componentIndex >= 0) {
            context.getSharedPreferences(MiniAppStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(ReminderScheduler.reminderKey(appId, screenIndex, componentIndex))
                .apply()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                ReminderScheduler.CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.reminder_channel_description)
            },
        )
        val openIntent = Intent(context, MainActivity::class.java)
            .setAction(ReminderScheduler.ACTION_PREFIX + appId)
            .putExtra(MainActivity.EXTRA_OPEN_APP_ID, appId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val contentIntent = PendingIntent.getActivity(
            context,
            appId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_notification_title))
            .setContentText(label)
            .setStyle(Notification.BigTextStyle().bigText(label))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(ReminderScheduler.reminderKey(appId, screenIndex, componentIndex), 0, notification)
    }
}
