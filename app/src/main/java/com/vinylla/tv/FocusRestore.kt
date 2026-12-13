package com.vinylla.tv

/**
 * 「最后点播的那首」与返回目标页解析（焦点恢复接线，纯 JVM 可单测）。
 *
 * 语义（总管拍板）：
 * - 只有**用户主动点选**才更新 lastPlayedKey：点播（playMetadata）、播放全部（playAll→第一首）、
 *   榜单/搜索/播放列表点播都写；**自动切歌（播完自动下一首）不更新**——避免从播放页返回时
 *   焦点跳到自动切到的那首。
 * - 返回目标页：从播放页返回时回到「发起这次播放的那个页面」，不是永远回首页。
 */
object FocusRestore {

    /** 轻量路由（与 MainActivity.Route 同构，纯逻辑可测）。 */
    enum class Origin { PLAYLIST_DETAIL, RANK_DETAIL, LIBRARY, SEARCH, HOME }

    /** key 格式 source|songmid（与 VoiceMediaLogic 一致）。 */
    fun encodeKey(source: String, songmid: String): String = "$source|$songmid"

    fun decodeKey(key: String?): Pair<String, String>? {
        if (key.isNullOrBlank()) return null
        val idx = key.indexOf('|')
        if (idx <= 0 || idx == key.length - 1) return null
        return key.substring(0, idx) to key.substring(idx + 1)
    }

    /** 从播放页返回时的目标 tab（MainActivity 的 TAB_* 常量语义）。 */
    const val TAB_HOME = 0
    const val TAB_LIBRARY = 1
    const val TAB_PLAYLIST = 2
    const val TAB_RANK = 3
    const val TAB_SEARCH = 4

    /** 来源 → 返回时该聚焦的 tab。 */
    fun returnTab(origin: Origin): Int = when (origin) {
        Origin.PLAYLIST_DETAIL -> TAB_PLAYLIST
        Origin.RANK_DETAIL -> TAB_RANK
        Origin.LIBRARY -> TAB_LIBRARY
        Origin.SEARCH -> TAB_SEARCH
        Origin.HOME -> TAB_HOME
    }
}
