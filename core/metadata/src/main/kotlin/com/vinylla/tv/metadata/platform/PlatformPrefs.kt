package com.vinylla.tv.metadata.platform

import android.content.Context
import android.content.SharedPreferences

/**
 * 「音乐平台」偏好：只存一个平台 id，落在 SharedPreferences。
 *
 * 存储位置：`vinylla_platform.xml`，key = `selected_platform`，值是 [Platform.id]（如 `"tx"`）。
 * 读的时候做两层兜底：没存过 / 值不认识 / 指向的平台上期还没支持，一律回退 [DEFAULT]（酷我），
 * 保证升级后首页不会因为偏好为空而白屏，也不会「选了酷狗但搜不出东西」。
 *
 * [PrefStore] 抽出来只为可单测：本机没有 Robolectric，直接依赖 Context 的代码没法在
 * JVM 单测里跑；生产走 [SharedPrefsStore]，测试注入内存实现。
 */
class PlatformPrefs internal constructor(private val store: PrefStore) {

    constructor(context: Context) : this(
        SharedPrefsStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        ),
    )

    /** 当前选中的平台；任何异常值都回退 [DEFAULT]。 */
    fun selected(): Platform =
        Platform.fromId(store.getString(KEY_SELECTED))?.takeIf { it.supported } ?: DEFAULT

    /**
     * 切换平台。
     *
     * 未支持的平台不写入（界面上这些选项本来就是置灰的），避免出现「偏好是 kg、
     * 但 kg 还没有 provider」的半坏状态。
     */
    fun select(platform: Platform) {
        if (platform.supported) store.putString(KEY_SELECTED, platform.id)
    }

    companion object {
        /** SharedPreferences 文件名。 */
        const val PREFS_NAME: String = "vinylla_platform"

        /** 选中平台的 key。 */
        const val KEY_SELECTED: String = "selected_platform"

        /** 默认平台：酷我。现有能力不能退化，所以默认值与首版实现保持一致。 */
        val DEFAULT: Platform = Platform.KW

        @Volatile
        private var instance: PlatformPrefs? = null

        fun get(context: Context): PlatformPrefs = instance ?: synchronized(this) {
            instance ?: PlatformPrefs(context).also { instance = it }
        }
    }
}

/** 只读/写一个字符串的最小存储面，便于单测注入。 */
internal interface PrefStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

private class SharedPrefsStore(private val prefs: SharedPreferences) : PrefStore {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}
