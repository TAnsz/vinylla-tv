package com.vinylla.tv.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 更新检查与下载。
 *
 * 源链（真机验证后定的兜底顺序，写死并逐源打日志）：
 * 1. GitHub API releases/latest（首选，能给完整 release 元数据含 digest）
 * 2. 纯文本版本文件 fastly.jsdelivr.net/gh/TAnsz/vinylla-tv@master/version.txt
 *    （GitHub API 在电视上常不可达；version.txt 一行 versionName，发布时同步改，
 *    `^\d+(\.\d+)*$` 校验防 CDN 返回 HTML 被当版本号）
 * APK 下载源链：GitHub release asset 直链 → ghproxy 镜像 → jsdelivr fastly（均不用 raw.githubusercontent.com）
 *
 * 每次失败日志格式：`异常类名+状态码+URL 主机名`（不打 query），TAG=UpdateWire 供电视抓取。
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

        // 源 1：GitHub API（重试一次）
        val json = fetchTextWithRetry("$API_URL/releases/latest", retries = 1)
        if (json != null) {
            val info = UpdateParser.parse(json)
            if (info != null) {
                prefs.edit().putLong("checked_at", System.currentTimeMillis()).apply()
                val next: UpdateState = if (UpdateParser.isNewer(info.tagName, localVersion())) {
                    UpdateState.Available(info).also { android.util.Log.i(WIRE, "GitHub API: 新版 ${it.info.tagName}") }
                } else {
                    UpdateState.UpToDate(manual).also { android.util.Log.i(WIRE, "GitHub API: 已是最新 (remote=${info.tagName})") }
                }
                state = next
                return next
            }
            android.util.Log.w(WIRE, "GitHub API: 200 但解析失败（无 .apk asset 或字段缺失）")
        }

        // 源 2：纯文本 version.txt（fastly jsdelivr，一行 versionName）
        val versionText = fetchText(VERSION_TXT_URL, timeouts = Pair(8_000, 10_000))
        if (versionText != null && VERSION_REGEX.matches(versionText.trim())) {
            val remote = versionText.trim()
            prefs.edit().putLong("checked_at", System.currentTimeMillis()).apply()
            val newer = UpdateParser.isNewer("v$remote", localVersion())
            android.util.Log.i(WIRE, "version.txt: remote=$remote local=${localVersion()} newer=$newer")
            val next: UpdateState = if (newer) {
                // 文本源没有 asset 元数据：apk 名按发布约定 tag 化推导，digest/size 走 size 兜底
                val tag = "v$remote"
                UpdateState.Available(
                    UpdateParser.UpdateInfo(
                        tagName = tag,
                        versionName = remote,
                        releaseNotes = null,
                        apkName = "app-debug.apk",
                        apkUrl = "https://github.com/TAnsz/vinylla-tv/releases/latest/download/app-debug.apk",
                        apkSize = null,
                        apkDigest = null,
                    ),
                )
            } else {
                UpdateState.UpToDate(manual)
            }
            state = next
            return next
        }
        android.util.Log.w(WIRE, "version.txt: 不可达或格式不符")

        val s = UpdateState.Failed("检查失败：GitHub API 与 version.txt 兜底源都不可达", manual)
        state = s
        return s
    }

    /** 下载 APK 到 filesDir/updates/。进度经 [onProgress]；失败删残留。 */
    suspend fun download(
        info: UpdateParser.UpdateInfo,
        onProgress: (Float) -> Unit = {},
    ): File? {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, info.apkName ?: "vinylla-tv.apk")
        val part = File(dir, file.name + ".part")
        val asset = info.apkName ?: "app-debug.apk"
        val sources = listOfNotNull(
            info.apkUrl,
            "https://ghproxy.net/https://github.com/TAnsz/vinylla-tv/releases/download/${info.tagName}/$asset",
            "https://github.com/TAnsz/vinylla-tv/releases/latest/download/$asset",
        )
        for (url in sources) {
            try {
                android.util.Log.i(WIRE, "下载尝试: ${hostOf(url)}")
                fetch(url, part, onProgress)
                if (verify(info, part)) {
                    if (!part.renameTo(file)) {
                        part.copyTo(file, overwrite = true)
                        part.delete()
                    }
                    android.util.Log.i(WIRE, "下载成功: ${hostOf(url)} ${file.length()} bytes")
                    state = UpdateState.ReadyToInstall(info, file.length())
                    return file
                }
                android.util.Log.w(WIRE, "下载完成但校验不过: ${hostOf(url)}")
            } catch (e: Exception) {
                android.util.Log.w(WIRE, "下载失败: ${e.javaClass.simpleName} ${hostOf(url)} ${e.message}")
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

    private suspend fun fetch(url: String, part: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) { fetchImpl(url, part, onProgress) }

    private fun fetchImpl(url: String, part: File, onProgress: (Float) -> Unit) {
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

    /** 带 UA 的 GET；失败返回 null，日志格式 `异常类名+状态码+主机名`（不打 query）。 */
    private suspend fun fetchText(url: String, timeouts: Pair<Int, Int>): String? = withContext(Dispatchers.IO) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = timeouts.first
            c.readTimeout = timeouts.second
            c.setRequestProperty("User-Agent", "vinylla-tv")
            try {
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                c.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                c.disconnect()
            }
        } catch (e: Exception) {
            android.util.Log.w(TAG, "fetch 失败: ${e.javaClass.simpleName} ${hostOf(url)} ${e.message}")
            null
        }
    }

    private suspend fun fetchTextWithRetry(url: String, retries: Int): String? = withContext(Dispatchers.IO) {
        repeat(retries + 1) { attempt ->
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8_000
                c.readTimeout = 10_000
                c.setRequestProperty("User-Agent", "vinylla-tv")
                try {
                    if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                    return@withContext c.inputStream.use { it.readBytes().decodeToString() }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "版本检查第 ${attempt + 1} 次失败: ${e.javaClass.simpleName} ${hostOf(url)} ${e.message}")
            }
        }
        null
    }

    private fun localVersion(): String = "v" + com.vinylla.tv.BuildConfig.VERSION_NAME

    private fun hostOf(url: String): String = runCatching { URL(url).host }.getOrDefault(url.substringBefore('/').take(40))

    companion object {
        private const val TAG = "UpdateChecker"
        const val WIRE = "UpdateWire"
        private const val PREFS = "update_prefs"
        private const val DIR = "updates"
        private const val API_URL = "https://api.github.com/repos/TAnsz/vinylla-tv"
        private const val VERSION_TXT_URL = "https://fastly.jsdelivr.net/gh/TAnsz/vinylla-tv@master/version.txt"

        /** version.txt 一行 versionName 的格式校验（防 CDN 返回 HTML）。 */
        val VERSION_REGEX = Regex("""^\d+(\.\d+)*$""")
    }
}
