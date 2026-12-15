package com.example.myweeklyplanner

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class PrayerRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE)
        val city = prefs.getString("prayer_city", "").orEmpty()
        val country = prefs.getString("prayer_country", "").orEmpty()
        val method = prefs.getString("prayer_method", "3").orEmpty()
        if (city.isBlank() || country.isBlank() || !prefs.getBoolean("global_alarm", true)) return Result.success()
        return try {
            val url = "https://api.aladhan.com/v1/timingsByCity?city=${URLEncoder.encode(city, "UTF-8")}" +
                "&country=${URLEncoder.encode(country, "UTF-8")}&method=${URLEncoder.encode(method, "UTF-8")}" 
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                requestMethod = "GET"
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val timings = JSONObject(body).getJSONObject("data").getJSONObject("timings")
            val fajr = timings.getString("Fajr").substringBefore(" ")
            val maghrib = timings.getString("Maghrib").substringBefore(" ")
            val dhuhr = timings.getString("Dhuhr").substringBefore(" ")
            schedulePrayerAlarm("auto-fajr", "Fajr Prayer", fajr)
            schedulePrayerAlarm("auto-maghrib", "Maghrib and Isha Prayer", maghrib)
            if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
                schedulePrayerAlarm("auto-friday", "Friday Prayer", dhuhr)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun schedulePrayerAlarm(id: String, title: String, time: String) {
        val parsed = SimpleDateFormat("HH:mm", Locale.US).parse(time) ?: return
        val parsedCalendar = Calendar.getInstance().apply { this.time = parsed }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, parsedCalendar.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, parsedCalendar.get(Calendar.MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) return
        val alarmIntent = Intent(applicationContext, ActivityAlarmReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("alarmId", "$id-${System.currentTimeMillis() / 86_400_000L}")
        }
        val alarmKey = "$id-${Calendar.getInstance().get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        applicationContext.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE).edit()
            .putString(alarmKey, "${cal.timeInMillis}|$title").apply()
        val pi = PendingIntent.getBroadcast(applicationContext, alarmKey.hashCode(), alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val once = OneTimeWorkRequestBuilder<PrayerRefreshWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork("prayer-refresh-now", ExistingWorkPolicy.REPLACE, once)
            val daily = PeriodicWorkRequestBuilder<PrayerRefreshWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("prayer-refresh-daily", ExistingPeriodicWorkPolicy.UPDATE, daily)
        }
    }
}
