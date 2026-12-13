package com.vinylla.tv.metadata.model

import android.content.Context
import android.util.Log
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.model.MusicUrlRequest
import com.vinylla.tv.source.model.MusicUrlResult
import com.vinylla.tv.source.model.PlayableMedia
import com.vinylla.tv.source.model.SourceInfo
import com.vinylla.tv.source.model.failureReason
import com.vinylla.tv.source.model.rejectReason
import com.vinylla.tv.source.model.toPlayableMedia
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val ACTION_MUSIC_URL = "musicUrl"
/** 元数据没给任何档位时的兜底：标准音质，最可能被音源支持。 */
private const val DEFAULT_QUALITY = "128k"

/** 音质优先级：从高到低，只在曲目真实提供的档位里挑。 */
private val QUALITY_PREFERENCE = listOf("flac24bit", "flac", "320k", "128k")

/** 首选档取址失败后的降级顺序，逐档重试到脚本真能给出地址。 */
private val FALLBACK_QUALITIES = listOf("flac24bit", "flac", "320k", "128k")

private const val NO_SOURCE_CODE = -1
private const val NO_SOURCE_MSG = "无可用音源"
private const val ALL_DISABLED_MSG = "已导入的音源全部处于停用状态，请到设置 → 音源管理里启用"
private const val ENGINE_MISSING_MSG = "音源未加载"
/** 与 `MainActivity` 的取址失败日志同 TAG，便于一次性捞出整条取址链路。 */
private const val TAG = "PlaybackWiring"
/** 调试日志：脚本最终收到的 musicInfo 全文，便于 `adb logcat -s LxMusicInfoWire` 抓取。 */
private const val MUSICINFO_TAG = "LxMusicInfoWire"

/**
 * 元数据 → 可播媒体：全链路唯一的取址入口。
 *
 * 只做三件事：按顺序挑已启用的音源（第一层换源，取址期）、把 [MusicMetadata] 拼成 lx 旧格式
 * musicInfo、把 [MusicUrlResult] 映射成 [ProviderResult]。成功/失败判定全部复用 `core/source`
 * 已有的 `toPlayableMedia()` / `failureReason()`，本类不再自带第二套判定。
 *
 * 换源只做取址期这一层：按 `sources` 列表顺序遍历所有 `enabled` 音源，第一个给出可播地址的即采用；
 * 单源失败只记一行日志继续下一个，全失败才整体失败并汇总各源原因。用户手选音源、优先级排序本期不做。
 *
 * 最前面还有一层 30 分钟内存缓存 [UrlCache]：命中直接返回，暂停恢复 / 重播同曲不再打音源。
 * 只缓存成功结果，失败照常重试；用户手选音质与自动挑音质分开记 key。
 */
class PlaybackResolver(
    private val manager: SourceManager,
    private val urlCache: UrlCache = UrlCache.get(),
    /** 调试开关：true 时 musicInfo 回到「只有酷我字段」的旧格式，用于真机 A/B 定位。 */
    private val legacyMusicInfo: Boolean = isLegacyMusicInfo(null),
) {

    suspend fun resolvePlayback(
        meta: MusicMetadata,
        quality: String? = null,
    ): ProviderResult<PlayableMedia> {
        urlCache.get(meta.source, meta.songmid, quality)?.let { cached ->
            Log.i(
                TAG,
                "取址缓存命中：source=${meta.source} songmid=${meta.songmid} quality=${quality ?: UrlCache.AUTO_QUALITY}",
            )
            return ProviderResult(data = cached)
        }

        val all = manager.sources.value
        val enabled = all.filter { it.enabled }
        if (enabled.isEmpty()) {
            return ProviderResult(
                data = null,
                // 区分「一个音源都没导入」和「导入了但全被停用」：
                // 后者用户只需去设置页打开开关，原来的统一文案会让人以为没导入。
                error = MetadataError.ScriptError(
                    NO_SOURCE_CODE,
                    if (all.isEmpty()) NO_SOURCE_MSG else ALL_DISABLED_MSG,
                ),
            )
        }

        // 同一首歌的所有音源/音质共用同一份 musicInfo；每曲只打一次完整 JSON（最多 800 字符）。
        val info = buildLxMusicInfo(meta, legacyMusicInfo)
        Log.i(MUSICINFO_TAG, "musicInfo(legacy=$legacyMusicInfo): ${info.take(800)}")

        // 第一层换源：按 sources 顺序把所有 enabled 音源逐个试过去，第一个拿到可播地址的就采用。
        // 单个源抛异常 / 返回 ScriptError / code 不为 200 / 地址为空，都只记一行日志继续下一个，
        // 整条链不因某个源出问题而中断。
        val failures = mutableListOf<String>()
        var engineMissingOnly = true
        enabled.forEachIndexed { index, source ->
            val attempt = try {
                resolveFrom(source, meta, quality, info)
            } catch (cancel: CancellationException) {
                // 协程被取消不算音源失败，照常向上抛，否则会把取消吞成一次普通取址失败。
                throw cancel
            } catch (t: Throwable) {
                ProviderResult(
                    data = null,
                    error = MetadataError.ScriptError(
                        NO_SOURCE_CODE,
                        t.message ?: t::class.java.simpleName,
                    ),
                )
            }

            val media = attempt.data
            if (media != null) {
                // PlayableMedia 没有 sourceId 字段，成功源只在这里留痕，不为日志改数据类。
                Log.i(TAG, "取址成功：第 ${index + 1}/${enabled.size} 个音源「${source.name}」(${source.id})")
                // 只缓存成功结果；key 里的 quality 为 null 表示「自动挑」，与用户手选档位分开。
                urlCache.put(meta.source, meta.songmid, quality, media)
                return ProviderResult(data = media)
            }

            val error = attempt.error ?: MetadataError.NoResult
            val reason = error.describe()
            Log.w(TAG, "取址失败：第 ${index + 1}/${enabled.size} 个音源「${source.name}」(${source.id})：$reason")
            failures += "${source.name}: $reason"
            if (!error.isEngineMissing()) {
                engineMissingOnly = false
            }
        }

        // 所有源都只是「引擎没加载」时沿用原文案（只有一个源时与换源前逐字相同），
        // 其余情况逐源列出原因，电视上看一眼就知道谁挂了。
        val message = if (engineMissingOnly) ENGINE_MISSING_MSG else failures.joinToString("；")
        return ProviderResult(data = null, error = MetadataError.ScriptError(NO_SOURCE_CODE, message))
    }

    /**
     * 单个音源的一次取址：首选音质 + 该源内部原有的降级重试。
     *
     * 不抛异常（除了协程取消）：`data` 非空即命中，`error` 是首个档位的失败原因，
     * 与换源前的整体返回值保持一致。
     */
    private suspend fun resolveFrom(
        source: SourceInfo,
        meta: MusicMetadata,
        quality: String?,
        info: String,
    ): ProviderResult<PlayableMedia> {
        val preferred = quality ?: pickQuality(meta)
        // 用户手选了音质就不再降级，尊重选择；否则按 FALLBACK_QUALITIES 逐档往下试：
        // 音源对不认识的档位常直接返回失败，试到脚本真能给出地址为止（最差用标准 128k）。
        val tries = if (quality == null) {
            listOf(preferred) + FALLBACK_QUALITIES.filter { it != preferred }
        } else {
            listOf(preferred)
        }

        var firstError: MetadataError? = null
        for (attemptQuality in tries) {
            val result = manager.requestMusicUrl(
                sourceId = source.id,
                request = MusicUrlRequest(
                    sourceId = source.id,
                    source = meta.source,
                    action = ACTION_MUSIC_URL,
                    info = info,
                    quality = attemptQuality,
                ),
            )
            result.toPlayableMedia()?.let { media ->
                // 完整地址进日志：80 字符 preview 会把文件名砍掉，误看成「半截地址」。
                Log.i(
                    TAG,
                    "取址成功：音源「${source.name}」quality=$attemptQuality " +
                        "len=${media.url.length} url=${media.url.take(300)}",
                )
                return ProviderResult(data = media)
            }
            // 脚本自称成功但地址过不了校验：拒绝，绝不交给播放器，继续下一档/下一源。
            result.rejectReason()?.let { reason ->
                Log.w(
                    "LxSource",
                    "reject-url reason=$reason source=${source.name} quality=$attemptQuality " +
                        "url=${result.url.take(300)}",
                )
            }
            if (firstError == null) firstError = result.toMetadataError()
        }
        return ProviderResult(data = null, error = firstError ?: MetadataError.NoResult)
    }

    /**
     * 首选音质：按曲目实际提供的档位挑，不凭空要一个音源给不了的档。
     *
     * 元数据 `types` 来自酷我 `N_MINFO`，是这首曲子真实可用的档位。
     * 原实现固定要 `320k`，很多曲目没有 320k，音源直接返回失败。
     */
    private fun pickQuality(meta: MusicMetadata): String {
        val available = meta.types.map { it.type }
        return QUALITY_PREFERENCE.firstOrNull { it in available }
            ?: available.firstOrNull()
            ?: DEFAULT_QUALITY
    }

    companion object {
        fun get(context: Context) = PlaybackResolver(
            manager = SourceManager.get(context),
            legacyMusicInfo = isLegacyMusicInfo(context),
        )
    }
}

/**
 * [MusicUrlResult] → [MetadataError]。
 *
 * 取不到引擎时 `SourceManager` 原样返回 `code = -1 / message = "音源未加载"`，按裁定原样透出，
 * 不再被 `failureReason()` 包装成「音源返回 code=-1：音源未加载」；其余失败一律用
 * `failureReason()` 的可读文本（code + 脚本原因 / 地址为空 / 地址不可播）。
 */
private fun MusicUrlResult.toMetadataError(): MetadataError =
    if (code == NO_SOURCE_CODE && message == ENGINE_MISSING_MSG) {
        MetadataError.ScriptError(NO_SOURCE_CODE, ENGINE_MISSING_MSG)
    } else {
        MetadataError.ScriptError(code, failureReason())
    }

/** `SourceManager` 取不到引擎时的原样透出错误，用于保住「音源未加载」这条老文案。 */
private fun MetadataError.isEngineMissing(): Boolean =
    this is MetadataError.ScriptError && code == NO_SOURCE_CODE && msg == ENGINE_MISSING_MSG

/** [MetadataError] → 一行可读原因，用于逐源日志和全失败汇总。 */
private fun MetadataError.describe(): String = when (this) {
    is MetadataError.ScriptError -> msg.ifBlank { "脚本错误 code=$code" }
    MetadataError.Timeout -> "超时"
    MetadataError.NoResult -> "无结果"
    is MetadataError.Network -> msg
    MetadataError.Unsupported -> "不支持"
}

/**
 * [MusicMetadata] → lx musicInfo（JSON 串），键名照 lx `src/utils/index.ts:82-123`。
 *
 * [legacy] = true 时输出 08:11 之前的旧格式：只有 name/singer/source/songmid/albumName/img/
 * albumId/interval/typeUrl/types/_types；false 时额外补 `hash` / `strMediaMid` /
 * `copyrightId` / `lrcUrl`（kg/tx/mg 取址脚本要读）。空值一律不写。
 *
 * 仅用于真机 A/B 定位：默认读取 [isLegacyMusicInfo] 的结果（false），不改变线上默认行为。
 */
internal fun buildLxMusicInfo(meta: MusicMetadata, legacy: Boolean): String = buildJsonObject {
    put("name", meta.name)
    put("singer", meta.singer)
    put("source", meta.source)
    put("songmid", meta.songmid)
    put("albumName", meta.albumName)
    put("img", meta.img)
    meta.albumId?.takeIf { it.isNotBlank() }?.let { id -> put("albumId", id) }
    if (!legacy) {
        meta.hash?.takeIf { it.isNotBlank() }?.let { value -> put("hash", value) }
        meta.strMediaMid?.takeIf { it.isNotBlank() }?.let { value -> put("strMediaMid", value) }
        meta.copyrightId?.takeIf { it.isNotBlank() }?.let { value -> put("copyrightId", value) }
        meta.lrcUrl?.takeIf { it.isNotBlank() }?.let { value -> put("lrcUrl", value) }
    }
    meta.intervalSec?.takeIf { it > 0 }?.let { sec -> put("interval", sec.toMinSecText()) }
    putJsonObject("typeUrl") {
        meta.typeUrl.forEach { (type, url) -> put(type, url) }
    }
    putJsonArray("types") {
        meta.types.forEach { type ->
            addJsonObject { put("type", type.type); put("size", type.size) }
        }
    }
    putJsonArray("_types") {
        meta.types.forEach { type ->
            addJsonObject { put("type", type.type); put("size", type.size) }
        }
    }
}.toString()

internal const val MUSICINFO_LEGACY_PROPERTY = "vinylla.muscinfo.legacy"
internal const val MUSICINFO_LEGACY_SETTING = "vinylla_musicinfo_legacy"
internal const val MUSICINFO_DEBUG_PREFS = "vinylla_debug"
internal const val MUSICINFO_LEGACY_PREF_KEY = "musicinfo_legacy"

/**
 * 调试开关读取顺序：
 * 1. JVM system property `vinylla.muscinfo.legacy`（本机/单测）；
 * 2. Android 全局设置 `vinylla_musicinfo_legacy`（真机用
 *    `adb shell settings put global vinylla_musicinfo_legacy 1`，删除用 `... delete global ...`）；
 * 3. SharedPreferences `vinylla_debug` 的 `musicinfo_legacy`（app 可写）。
 * 改完重启 App 生效（构造 PlaybackResolver 时读一次）。
 */
internal fun isLegacyMusicInfo(context: Context?): Boolean {
    System.getProperty(MUSICINFO_LEGACY_PROPERTY)?.trim()?.let { value ->
        return value.equals("true", ignoreCase = true) || value == "1"
    }
    if (context != null) {
        val global = runCatching {
            android.provider.Settings.Global.getString(
                context.contentResolver,
                MUSICINFO_LEGACY_SETTING,
            )
        }.getOrNull()
        if (global != null) {
            return global.trim().let { it.equals("true", ignoreCase = true) || it == "1" }
        }
        val pref = runCatching {
            context.getSharedPreferences(MUSICINFO_DEBUG_PREFS, Context.MODE_PRIVATE)
                .getBoolean(MUSICINFO_LEGACY_PREF_KEY, false)
        }.getOrNull()
        if (pref != null) return pref
    }
    return false
}

private fun Long.toMinSecText(): String =
    "${(this / 60).toString().padStart(2, '0')}:${(this % 60).toString().padStart(2, '0')}"
