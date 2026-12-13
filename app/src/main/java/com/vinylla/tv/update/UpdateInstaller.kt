package com.vinylla.tv.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * 拉起系统安装器（照 Aerial 的 openInstaller）：
 * FileProvider authority "<pkg>.files"、ACTION_VIEW + package-archive MIME。
 * TV 上系统安装器会自己出确认页（遥控器可操作），我们不做静默安装。
 */
object UpdateInstaller {

    /** true = 安装器已拉起。 */
    fun install(context: Context, apk: File): Boolean {
        if (!apk.isFile) return false
        val uri = FileProvider.getUriForFile(
            context.applicationContext,
            "${context.packageName}.files",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            android.util.Log.w("UpdateInstaller", "拉起安装器失败: ${e.message}")
            false
        }
    }

    /** 清掉旧下载（启动时清理 1 小时前的残留，照 Aerial 的做法）。 */
    fun purgeStale(context: Context) {
        val dir = File(context.filesDir, "updates")
        dir.listFiles()?.forEach {
            if (System.currentTimeMillis() - it.lastModified() > 60 * 60 * 1000L) it.delete()
        }
    }
}
