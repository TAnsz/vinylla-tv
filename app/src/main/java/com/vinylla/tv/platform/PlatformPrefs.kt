package com.vinylla.tv.platform

import android.content.Context
import android.content.SharedPreferences
import com.vinylla.tv.metadata.platform.Platform

/**
 * 平台偏好：MainActivity 持有唯一实例（remember { PlatformPrefs(context) }），
 * 首页 / 搜索页 / 设置页三处切换都落到 [select]，保证显示同步。
 *
 * SharedPreferences 文件名 "platform_prefs"，key "selected_platform"，值是 [Platform.id]。
 * 读取到未知 id（例如老数据或接口变化）时回退到默认 KW，不让首页白屏。
 */
class PlatformPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("platform_prefs", Context.MODE_PRIVATE)

    fun selected(): Platform {
        val id = prefs.getString(KEY_SELECTED, null) ?: return Platform.KW
        return Platform.entries.firstOrNull { it.id == id } ?: Platform.KW
    }

    fun select(p: Platform) {
        prefs.edit().putString(KEY_SELECTED, p.id).apply()
    }

    private companion object {
        const val KEY_SELECTED = "selected_platform"
    }
}
