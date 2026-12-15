package com.example.myweeklyplanner

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat

object AlarmNotifications {
    const val CHANNEL_ID = "planner_activity_alarms"
    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Activity alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders when planner activities start"
                setSound(RingtoneManager.getDefaultUri(when (context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE).getString("sound", "alarm")) {
                    "notification" -> RingtoneManager.TYPE_NOTIFICATION
                    "ringtone" -> RingtoneManager.TYPE_RINGTONE
                    else -> RingtoneManager.TYPE_ALARM
                }), null)
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class ActivityAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmNotifications.createChannel(context)
        val title = intent.getStringExtra("title") ?: "Planner activity"
        val notification = NotificationCompat.Builder(context, AlarmNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("Your scheduled activity starts now")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify((intent.getStringExtra("alarmId") ?: title).hashCode(), notification)
    }
}

class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        val prefs = context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        prefs.all.forEach { (id, value) ->
            val parts = (value as? String)?.split("|", limit = 2) ?: return@forEach
            val at = parts[0].toLongOrNull() ?: return@forEach
            if (at <= System.currentTimeMillis()) return@forEach
            val alarmIntent = Intent(context, ActivityAlarmReceiver::class.java).apply {
                putExtra("title", parts.getOrElse(1) { "Planner activity" })
                putExtra("alarmId", id)
            }
            val pending = PendingIntent.getBroadcast(context, id.hashCode(), alarmIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) manager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pending)
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) manager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pending)
            else manager.setExact(android.app.AlarmManager.RTC_WAKEUP, at, pending)
        }
    }
}
