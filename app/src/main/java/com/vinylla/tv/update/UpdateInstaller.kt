package com.vinylla.tv.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 安装路径（核对规格 §3，照 Aerial 的 PackageInstaller 会话）：
 * 1. PackageInstaller 会话 + MODE_FULL_INSTALL + PACKAGE_SOURCE_OTHER（Android 13 起不加这个
 *    会被系统限制应用设置，Aerial 实测 TCL 上每次更新后守护被关）；
 * 2. setRequireUserAction(USER_ACTION_NOT_REQUIRED) 走静默路径——**只对「上次由本应用安装」的包
 *    生效**：我们是 adb 首装的，第一次更新必然弹系统确认页（遥控器 D-pad 可操作），
 *    用户确认过一次后后续更新才可能免确认。绝不给用户「永远静默」的错觉。
 * 3. 静默失败（STATUS_PENDING_USER_ACTION 等）回退 ACTION_VIEW + FileProvider 拉起系统安装器。
 */
object UpdateInstaller {

    /** true = 已提交会话或已拉起安装器。 */
    fun install(context: Context, apk: File): Boolean {
        if (!apk.isFile) return false
        return installBySession(context, apk) || openInstaller(context, apk)
    }

    /** PackageInstaller 会话提交。失败返回 false 由调用方回退。 */
    private fun installBySession(context: Context, apk: File): Boolean = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_OTHER)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite(apk.name, 0, apk.length()).use { out ->
                apk.inputStream().use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }
            val intentSender = android.app.PendingIntent.getBroadcast(
                context,
                apk.name.hashCode(),
                Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE,
            ).intentSender
            session.commit(intentSender)
            true
        } finally {
            session.close()
        }
    }.getOrElse {
        android.util.Log.w(TAG, "PackageInstaller 会话失败，回退 ACTION_VIEW: ${it.message}")
        false
    }

    /** 兜底：ACTION_VIEW + FileProvider 拉起系统安装器。 */
    private fun openInstaller(context: Context, apk: File): Boolean {
        val uri: Uri = FileProvider.getUriForFile(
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
            android.util.Log.w(TAG, "拉起安装器失败: ${e.message}")
            false
        }
    }

    /** 清掉旧下载（启动时清理 1 小时前的残留）。 */
    fun purgeStale(context: Context) {
        File(context.filesDir, "updates").listFiles()?.forEach {
            if (System.currentTimeMillis() - it.lastModified() > 60 * 60 * 1000L) it.delete()
        }
    }

    const val ACTION_INSTALL_RESULT = "com.vinylla.tv.UPDATE_INSTALL_RESULT"

    private const val TAG = "UpdateInstaller"
}
