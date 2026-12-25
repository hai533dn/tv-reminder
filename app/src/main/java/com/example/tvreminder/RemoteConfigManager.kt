package com.example.tvreminder

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread

data class ReminderConfig(
    val maxHours: Double,
    val milestoneMinutes: Long,
    val countdownSeconds: Int,
    val title: String,
    val tomorrowDayName: String,
    val tomorrowSubjects: String
)

object RemoteConfigManager {
    private const val CONFIG_URL = "https://gist.githubusercontent.com/hai533dn/tv_config.json"
    private const val PREFS_NAME = "tv_reminder_prefs"
    private const val KEY_CACHED_JSON = "cached_json"

    fun fetchAndCacheConfig(context: Context, onComplete: ((ReminderConfig) -> Unit)? = null) {
        thread {
            try {
                if (CONFIG_URL.startsWith("http") && !CONFIG_URL.contains("TEN_USER")) {
                    // Thêm tham số thời gian để vượt qua bộ nhớ đệm (cache) 5 phút của GitHub
                    val freshUrl = "$CONFIG_URL?t=${System.currentTimeMillis()}"
                    val connection = (URL(freshUrl).openConnection() as HttpURLConnection).apply {
                        useCaches = false
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    val jsonText = connection.inputStream.bufferedReader().use { it.readText() }

                    // Kiểm tra định dạng JSON hợp lệ trước khi lưu vào máy
                    JSONObject(jsonText)
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_CACHED_JSON, jsonText)
                        .apply()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                val config = getConfig(context)
                onComplete?.invoke(config)
            }
        }
    }

    fun getConfig(context: Context): ReminderConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_CACHED_JSON, null)

        val calendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val dayName = when (dayOfWeek) {
            Calendar.MONDAY -> "thứ hai"
            Calendar.TUESDAY -> "thứ ba"
            Calendar.WEDNESDAY -> "thứ tư"
            Calendar.THURSDAY -> "thứ năm"
            Calendar.FRIDAY -> "thứ sáu"
            Calendar.SATURDAY -> "thứ bảy"
            else -> "chủ nhật"
        }

        if (jsonStr != null) {
            try {
                val obj = JSONObject(jsonStr)
                val timetable = obj.optJSONObject("timetable")
                val subjects = timetable?.optString(dayOfWeek.toString())
                    ?: "Chưa có lịch học ngày mai"

                return ReminderConfig(
                    maxHours = obj.optDouble("maxHours", 2.0),
                    milestoneMinutes = obj.optLong("milestoneMinutes", 30L),
                    countdownSeconds = obj.optInt("countdownSeconds", 20),
                    title = obj.optString("title", "Xem ít thôi, nhớ lịch học nhé! - RamBapFamily"),
                    tomorrowDayName = dayName,
                    tomorrowSubjects = subjects
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val defaultSubjects = when (dayOfWeek) {
            Calendar.MONDAY -> "SÁNG: Chào cờ | Toán | Tiếng Việt | Tiếng Việt |-| CHIỀU: Toán (TC) | Tiếng Anh | TV (TC)"
            Calendar.TUESDAY -> "SÁNG: Tiếng Anh | Toán | Tiếng Việt | Âm nhạc |-| CHIỀU: Đạo đức | Tiếng Anh | Mỹ thuật"
            Calendar.WEDNESDAY -> "SÁNG: Tiếng Việt | Tiếng Việt | Toán | Công nghệ |-| CHIỀU: TV (TC) | Khoa học | Toán (TC)"
            Calendar.THURSDAY -> "SÁNG:: Tiếng Việt | Toán | Tiếng Anh | HĐTN |-| CHIỀU: TĐTV | GDTC | Tin học"
            Calendar.FRIDAY -> "SÁNG: LSĐL | GDTC | Tiếng Việt | Khoa học |-| CHIỀU: Toán | SHL | LSĐL"
            Calendar.SATURDAY -> "Nghỉ cuối tuần - Nhớ ôn bài nhé!"
            else -> "Nghỉ cuối tuần - Chuẩn bị sách vở cho thứ hai!"
        }

        return ReminderConfig(
            maxHours = 2.0,
            milestoneMinutes = 30L,
            countdownSeconds = 20,
            title = "Xem ít thôi, nhớ lịch học nhé! - RamBapFamily",
            tomorrowDayName = dayName,
            tomorrowSubjects = defaultSubjects
        )
    }
}
