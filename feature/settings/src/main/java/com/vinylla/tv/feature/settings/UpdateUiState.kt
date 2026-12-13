package com.vinylla.tv.feature.settings

/**
 * 更新 UI 的状态机：全部由 app 层（联调的 UpdateChecker/Downloader）驱动，
 * 本组件只渲染与回调，不读网络、不读存储。
 */
data class UpdateUiState(
    val checking: Boolean = false,
    val availableVersion: String? = null,
    val notes: String? = null,
    val sizeText: String? = null,
    val downloading: Boolean = false,
    val progressPercent: Int = 0,
    val readyToInstall: Boolean = false,
    val error: String? = null,
) {
    /** 弹层是否应显示：任一非默认状态即显示。 */
    val dialogVisible: Boolean
        get() = checking || availableVersion != null || downloading || readyToInstall || error != null
}
