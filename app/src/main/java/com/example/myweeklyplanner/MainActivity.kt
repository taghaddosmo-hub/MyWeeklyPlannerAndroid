package com.example.myweeklyplanner

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.graphics.Color
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var assetLoader: WebViewAssetLoader

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(23, 35, 50)
        window.navigationBarColor = Color.rgb(243, 245, 250)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        AlarmNotifications.createChannel(this)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4001)
        }
        assetLoader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        webView = WebView(this)
        webView.setBackgroundColor(Color.rgb(243, 245, 250))
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.addJavascriptInterface(PlannerBridge(this), "AndroidBridge")
        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = assetLoader.shouldInterceptRequest(request.url)
        }
        webView.webChromeClient = WebChromeClient()
        setContentView(webView)
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    inner class PlannerBridge(private val context: Context) {
        @JavascriptInterface fun configurePrayerLocation(city: String, country: String, method: String) {
            context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE).edit()
                .putString("prayer_city", city).putString("prayer_country", country).putString("prayer_method", method).apply()
            PrayerRefreshWorker.enqueue(context)
        }
        @JavascriptInterface fun scheduleAlarm(id: String, title: String, atMillis: Long) {
            if (atMillis <= System.currentTimeMillis()) return
            context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE).edit().putString(id, "$atMillis|$title").apply()
            val intent = Intent(context, ActivityAlarmReceiver::class.java).apply {
                putExtra("title", title)
                putExtra("alarmId", id)
            }
            val pi = PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val am = getSystemService(ALARM_SERVICE) as AlarmManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                else am.setExact(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        }
        @JavascriptInterface fun setAlarmSound(sound: String) {
            val prefs = context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE)
            val previous = prefs.getString("sound", "alarm")
            if (previous != sound) {
                prefs.edit().putString("sound", sound).apply()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getSystemService(NotificationManager::class.java).deleteNotificationChannel(AlarmNotifications.CHANNEL_ID)
                AlarmNotifications.createChannel(context)
            }
        }
        @JavascriptInterface fun setGlobalAlarm(enabled: Boolean) {
            context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE).edit().putBoolean("global_alarm", enabled).apply()
            if (!enabled) cancelAllAlarms() else PrayerRefreshWorker.enqueue(context)
        }
        @JavascriptInterface fun cancelAllAlarms() {
            val prefs = context.getSharedPreferences("planner_alarms", Context.MODE_PRIVATE)
            val am = getSystemService(ALARM_SERVICE) as AlarmManager
            val configKeys = setOf("sound", "prayer_city", "prayer_country", "prayer_method", "global_alarm")
            prefs.all.keys.filter { it !in configKeys }.forEach { id ->
                val alarmIntent = Intent(context, ActivityAlarmReceiver::class.java)
                val pi = PendingIntent.getBroadcast(context, id.hashCode(), alarmIntent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                if (pi != null) am.cancel(pi)
                prefs.edit().remove(id).apply()
            }
        }
        @JavascriptInterface fun openAzango() {
            runOnUiThread {
                val candidates = listOf("mobi.raimon.SayAzan", "com.azango", "com.azan.go")
                val launch = candidates.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
                if (launch != null) startActivity(launch)
                else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=Azangoo&c=apps")))
            }
        }
        @JavascriptInterface fun openExactAlarmSettings() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runOnUiThread {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
    }

    @Deprecated("Deprecated in Android API; retained for compatibility")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
    override fun onDestroy() { if (::webView.isInitialized) { webView.stopLoading(); webView.destroy() }; super.onDestroy() }
}
