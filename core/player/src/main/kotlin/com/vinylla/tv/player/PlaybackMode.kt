package com.vinylla.tv.player

import android.content.Context
import android.content.SharedPreferences

/** 播放模式：列表循环 / 单曲循环 / 顺序播（到末停）/ 随机。 */
enum class PlaybackMode {
    LIST_LOOP,
    SINGLE_LOOP,
    SEQUENTIAL,
    SHUFFLE,
}

/**
 * 播放模式偏好：SharedPreferences 文件 "playback_prefs"，key "mode"，存枚举名。
 * 坏值 / 空值回落默认 [DEFAULT]（LIST_LOOP）。
 */
class PlaybackModePrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(): PlaybackMode =
        prefs.getString(KEY_MODE, null)?.let { stored ->
            runCatching { PlaybackMode.valueOf(stored) }.getOrNull()
        } ?: DEFAULT

    fun set(mode: PlaybackMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    companion object {
        const val PREFS_NAME = "playback_prefs"
        const val KEY_MODE = "mode"
        val DEFAULT: PlaybackMode = PlaybackMode.LIST_LOOP
    }
}
