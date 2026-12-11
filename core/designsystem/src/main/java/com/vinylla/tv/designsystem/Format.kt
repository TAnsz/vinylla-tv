package com.vinylla.tv.designsystem

/**
 * 时长格式化：秒数 → "m:ss"（超过 1 小时为 "h:mm:ss"）。
 * 只在这里写一份，UI 各处统一调用。
 */
fun formatDuration(totalSeconds: Long?): String {
    val s = totalSeconds ?: return ""
    if (s < 0) return ""
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, sec)
    } else {
        "%d:%02d".format(m, sec)
    }
}
