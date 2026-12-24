package com.example.tvreminder

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var countDownTimer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!hasUsageStatsPermission()) {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val serviceIntent = Intent(this, WatchMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }

        val webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        setContentView(webView)

        val initialConfig = RemoteConfigManager.getConfig(this)
        renderScreen(webView, initialConfig)

        RemoteConfigManager.fetchAndCacheConfig(this) { updatedConfig ->
            runOnUiThread {
                renderScreen(webView, updatedConfig)
            }
        }
    }

    private fun renderScreen(webView: WebView, config: ReminderConfig) {
        val watchedHours = getTodayYoutubeHours()
        val htmlContent = buildHtml(
            watched = watchedHours,
            max = config.maxHours,
            day = config.tomorrowDayName,
            subjects = config.tomorrowSubjects,
            title = config.title,
            countdown = config.countdownSeconds
        )
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)

        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(config.countdownSeconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {}
            override fun onFinish() {
                finishAndRemoveTask()
            }
        }.start()
    }

    private fun getTodayYoutubeHours(): Double {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            calendar.timeInMillis,
            System.currentTimeMillis()
        )
        val ytTimeMs = stats?.filter { it.packageName.contains("youtube") }
            ?.sumOf { it.totalTimeInForeground } ?: 0L

        val hours = ytTimeMs / (1000.0 * 60 * 60)
        return String.format(Locale.US, "%.1f", hours).toDouble()
    }

    private fun hasUsageStatsPermission(): Boolean {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val time = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, time - 1000 * 60, time)
        return !stats.isNullOrEmpty()
    }

    private fun buildHtml(
        watched: Double,
        max: Double,
        day: String,
        subjects: String,
        title: String,
        countdown: Int
    ): String {
        val percent = ((watched / max) * 100).coerceIn(5.0, 100.0)
        return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
                body { background: #1693d1; color: #fff; font-family: sans-serif; height: 100vh; margin: 0; display: flex; align-items: center; justify-content: center; overflow: hidden; }
                .box { width: 80%; display: flex; flex-direction: column; gap: 24px; }
                h1 { color: #ffe047; font-size: 4.2vw; margin: 0; font-weight: 800; }
                .stat { font-size: 2.2vw; margin: 0; }
                .bar-bg { width: 65%; height: 16px; background: rgba(255,255,255,0.35); border-radius: 10px; overflow: hidden; }
                .bar-fill { width: $percent%; height: 100%; background: #ffe047; }
                .sched { font-size: 2vw; line-height: 1.5; }
                .timer { font-size: 1.5vw; opacity: 0.85; margin-top: 20px; }
            </style>
            </head>
            <body>
                <div class="box">
                    <h1>$title</h1>
                    <p class="stat">Hôm nay con đã xem $watched giờ. Mỗi ngày xem tối đa ${max.toInt()} giờ.</p>
                    <div class="bar-bg"><div class="bar-fill"></div></div>
                    <div class="sched">
                        <div>Lịch học ngày mai, $day</div>
                        <div><b>$subjects</b></div>
                    </div>
                    <div class="timer">Màn hình này tự đóng sau <span id="t">$countdown</span> giây</div>
                </div>
                <script>
                    let s = $countdown;
                    setInterval(() => { if(s > 0) document.getElementById('t').innerText = --s; }, 1000);
                </script>
            </body>
            </html>
        """.trimIndent()
    }

    override fun onDestroy() {
        countDownTimer?.cancel()
        super.onDestroy()
    }
}
