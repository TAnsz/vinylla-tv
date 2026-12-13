package com.vinylla.tv.update

/**
 * 更新状态（设置页 UI 三态 + 下载进度）。
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data class Available(val info: UpdateParser.UpdateInfo) : UpdateState
    data class UpToDate(val manual: Boolean) : UpdateState
    data class Downloading(val fraction: Float) : UpdateState
    data class ReadyToInstall(val info: UpdateParser.UpdateInfo, val fileBytes: Long) : UpdateState
    data class Failed(val message: String, val manual: Boolean) : UpdateState
}

/**
 * 检查节流：24 小时内已检查过则跳过自动检查（手动检查不受限）。
 */
object UpdateThrottle {

    const val THROTTLE_MS: Long = 24L * 60 * 60 * 1000

    /** true = 允许自动检查。 */
    fun shouldAutoCheck(lastCheckAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        lastCheckAtMs <= 0 || (nowMs - lastCheckAtMs) >= THROTTLE_MS
}
