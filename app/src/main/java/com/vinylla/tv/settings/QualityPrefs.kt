package com.vinylla.tv.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * 音质偏好：存字符串 `auto` / `flac24bit` / `flac` / `320k` / `128k`，默认 auto。
 *
 * SharedPreferences 文件 "quality_prefs"，key "selected_quality"。
 * 读取到未知值回退 auto（不让坏值把取址卡死）。
 */
class QualityPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** null 表示「自动挑」——直接传给 resolvePlayback 的 quality 参数。 */
    fun selected(): String? =
        prefs.getString(KEY_SELECTED, QUALITY_AUTO)?.takeIf { it != QUALITY_AUTO }

    fun select(value: String) {
        val v = if (ALLOWED.any { it.equals(value, ignoreCase = true) }) value.lowercase() else QUALITY_AUTO
        prefs.edit().putString(KEY_SELECTED, v).apply()
    }

    companion object {
        const val PREFS_NAME = "quality_prefs"
        const val KEY_SELECTED = "selected_quality"
        const val QUALITY_AUTO = "auto"

        val ALLOWED = listOf("auto", "flac24bit", "flac", "320k", "128k")

        @Volatile
        private var instance: QualityPrefs? = null

        fun get(context: Context): QualityPrefs = instance ?: synchronized(this) {
            instance ?: QualityPrefs(context).also { instance = it }
        }
    }
}
