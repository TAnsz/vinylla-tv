package com.vinylla.tv.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 更新检查与下载（app 层，OkHttp 不在此模块限制内用 HttpURLConnection，照 Aerial 的 fetch 模式）。
 *
 * 更新源：
 * - 版本信息：GitHub API releases/latest（UA 必带，超时 8s/10s，失败重试一次）
 * - APK 下载：GitHub release asset 直链，失败回退 jsdelivr fastly 线路（绝不 raw.githubusercontent.com）
 *
 * 下载：filesDir/updates/app-debug.apk（release 为 app-release.apk，按 artifact 名），
 * 临时 .part 文件写完 rename；校验：优先 digest sha256，其次 size；失败删残留可重试。
 */
class UpdateChecker(private val context: android.content.Context) {

    var state: UpdateState = UpdateState.Idle
        private set

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    fun lastCheckAt(): Long = prefs.getLong("checked_at", 0)

    fun shouldAutoCheck(): Boolean = UpdateThrottle.shouldAutoCheck(lastCheckAt())

    /** 检查更新（后台调用）。manual=true 不受节流限制且失败给原因。 */
    suspend fun check(manual: Boolean): UpdateState {
        state = UpdateState.Checking(manual)
        val json = fetchWithRetry("$API_URL/releases/latest", retries = 1) ?: run {
            val s = UpdateState.Failed("检查失败：GitHub 不可达（已重试一次）", manual)
            state = s
            return s
        }
        val info = UpdateParser.parse(json) ?: run {
            val s = if (manual) UpdateState.Failed("远端 release 没有 .apk 附件或字段缺失", manual) else UpdateState.Idle
            state = s
            return s
        }
        prefs.edit().putLong("checked_at", System.currentTimeMillis()).apply()
        val next: UpdateState = if (UpdateParser.isNewer(info.tagName, localVersion())) {
            UpdateState.Available(info)
        } else {
            UpdateState.UpToDate(manual)
        }
        state = next
        return next
    }

    /** 下载 APK 到 filesDir/updates/。manual 进度经 [onProgress] 回调；失败删残留。 */
    suspend fun download(
        info: UpdateParser.UpdateInfo,
        onProgress: (Float) -> Unit = {},
    ): File? {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, info.apkName ?: "vinylla-tv.apk")
        val part = File(dir, file.name + ".part")
        val sources = buildList {
            info.apkUrl?.let { add(it) }
            // jsdelivr fastly 备用：镜像 release asset（tag 换算）
            if (info.apkName != null) {
                add("https://cdn.jsdelivr.net/gh/TAnsz/vinylla-tv@${info.tagName}/$RELEASE_ASSET_DIR/${info.apkName}")
            }
        }
        for (url in sources) {
            try {
                fetch(url, part, onProgress)
                if (verify(info, part)) {
                    if (!part.renameTo(file)) {
                        part.copyTo(file, overwrite = true)
                        part.delete()
                    }
                    state = UpdateState.ReadyToInstall(info, file.length())
                    return file
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "下载失败 $url: ${e.message}")
            }
            part.delete()
        }
        state = UpdateState.Failed("下载失败：所有线路都不完整", manual = true)
        return null
    }

    /** 校验：digest 优先，其次 size（都没有就只验「文件非空」）。 */
    private fun verify(info: UpdateParser.UpdateInfo, file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        info.apkDigest?.let { expected ->
            return sha256(file).equals(expected, ignoreCase = true)
        }
        info.apkSize?.let { expected ->
            return file.length() == expected
        }
        return true
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fetch(url: String, part: File, onProgress: (Float) -> Unit) {
        part.delete()
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "vinylla-tv")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                java.io.FileOutputStream(part).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val frac = if (total > 0) done.toFloat() / total else 0f
                        if ((frac * 100).toInt() != shown) {
                            shown = (frac * 100).toInt()
                            onProgress(frac)
                        }
                    }
                }
            }
            if (total > 0 && done != total) error("字节数不齐 $done/$total")
        } finally {
            c.disconnect()
        }
    }

    private suspend fun fetchWithRetry(url: String, retries: Int): String? {
        repeat(retries + 1) { attempt ->
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8_000
                c.readTimeout = 10_000
                c.setRequestProperty("User-Agent", "vinylla-tv")
                try {
                    if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                    return c.inputStream.use { it.readBytes().decodeToString() }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "版本检查第 ${attempt + 1} 次失败: ${e.message}")
            }
        }
        return null
    }

    private fun localVersion(): String = "v" + com.vinylla.tv.BuildConfig.VERSION_NAME

    companion object {
        private const val TAG = "UpdateChecker"
        private const val PREFS = "update_prefs"
        private const val DIR = "updates"
        private const val API_URL = "https://api.github.com/repos/TAnsz/vinylla-tv"
        private const val RELEASE_ASSET_DIR = ""
    }
}
