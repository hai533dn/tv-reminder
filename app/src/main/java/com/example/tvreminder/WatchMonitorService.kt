package com.example.tvreminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.util.Calendar

class WatchMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val checkIntervalMs = 10_000L
    private var lastRemindedMilestoneMinutes = 0L

    private val monitorRunnable = object : Runnable {
        override fun run() {
            checkAndTriggerReminder()
            handler.postDelayed(this, checkIntervalMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        handler.post(monitorRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun checkAndTriggerReminder() {
        val currentApp = getForegroundPackageName()
        if (currentApp == null || !currentApp.contains("youtube")) return

        val watchedMinutes = getTodayYoutubeMinutes()
        val config = RemoteConfigManager.getConfig(this)
        val milestoneStep = config.milestoneMinutes

        if (watchedMinutes >= milestoneStep && watchedMinutes / milestoneStep > lastRemindedMilestoneMinutes / milestoneStep) {
            lastRemindedMilestoneMinutes = watchedMinutes
            RemoteConfigManager.fetchAndCacheConfig(this) {
                launchReminderScreen()
            }
        }
    }

    private fun launchReminderScreen() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun getForegroundPackageName(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val time = System.currentTimeMillis()
        val events = usm.queryEvents(time - 15_000, time)
        val event = UsageEvents.Event()
        var currentPackage: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                currentPackage = event.packageName
            }
        }
        return currentPackage
    }

    private fun getTodayYoutubeMinutes(): Long {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val stats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            calendar.timeInMillis,
            System.currentTimeMillis()
        )
        val ytTimeMs = stats?.filter { it.packageName.contains("youtube") }
            ?.sumOf { it.totalTimeInForeground } ?: 0L
        return ytTimeMs / (1000 * 60)
    }

    private fun startForegroundNotification() {
        val channelId = "tv_reminder_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Giám sát thời gian xem TV",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Nhắc lịch học đang bật")
            .setContentText("Đang theo dõi thời gian xem YouTube")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(101, notification)
    }

    override fun onDestroy() {
        handler.removeCallbacks(monitorRunnable)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
