package com.vinylla.tv.metadata.model

import android.content.Context
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.model.MusicUrlRequest
import com.vinylla.tv.source.model.MusicUrlResult
import com.vinylla.tv.source.model.PlayableMedia
import com.vinylla.tv.source.model.failureReason
import com.vinylla.tv.source.model.toPlayableMedia
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val ACTION_MUSIC_URL = "musicUrl"
private const val DEFAULT_QUALITY = "320k"
private const val NO_SOURCE_CODE = -1
private const val NO_SOURCE_MSG = "无可用音源"
private const val ALL_DISABLED_MSG = "已导入的音源全部处于停用状态，请到设置 → 音源管理里启用"
private const val ENGINE_MISSING_MSG = "音源未加载"

/**
 * 元数据 → 可播媒体：全链路唯一的取址入口。
 *
 * 只做三件事：挑一个已启用的音源、把 [MusicMetadata] 拼成 lx 旧格式 musicInfo、把
 * [MusicUrlResult] 映射成 [ProviderResult]。成功/失败判定全部复用 `core/source` 已有的
 * `toPlayableMedia()` / `failureReason()`，本类不再自带第二套判定。
 *
 * 多音源优先级与用户手选音源本期不做：固定取 `sources` 里第一个 `enabled` 的音源。
 */
class PlaybackResolver(private val manager: SourceManager) {

    suspend fun resolvePlayback(
        meta: MusicMetadata,
        quality: String? = null,
    ): ProviderResult<PlayableMedia> {
        val all = manager.sources.value
        val sourceId = all.firstOrNull { it.enabled }?.id
            ?: return ProviderResult(
                data = null,
                // 区分「一个音源都没导入」和「导入了但全被停用」：
                // 后者用户只需去设置页打开开关，原来的统一文案会让人以为没导入。
                error = MetadataError.ScriptError(
                    NO_SOURCE_CODE,
                    if (all.isEmpty()) NO_SOURCE_MSG else ALL_DISABLED_MSG,
                ),
            )

        val result = manager.requestMusicUrl(
            sourceId = sourceId,
            request = MusicUrlRequest(
                sourceId = sourceId,
                source = meta.source,
                action = ACTION_MUSIC_URL,
                info = meta.toLxMusicInfo(),
                quality = quality ?: DEFAULT_QUALITY,
            ),
        )

        result.toPlayableMedia()?.let { media -> return ProviderResult(data = media) }
        return ProviderResult(data = null, error = result.toMetadataError())
    }

    companion object {
        fun get(context: Context) = PlaybackResolver(SourceManager.get(context))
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

/**
 * [MusicMetadata] → lx 旧格式 musicInfo（JSON 串），键名照 lx `src/utils/index.ts:82-123`。
 *
 * 只填 kw 会读的键；`hash` / `strMediaMid` / `copyrightId` 是 kg/tx/mg 的字段，kw 不带，这里不造。
 * `interval` 用 lx 的 `mm:ss` 文本（秒数由 `intervalSec` 换算），没有秒数就不给该键。
 */
private fun MusicMetadata.toLxMusicInfo(): String = buildJsonObject {
    put("name", name)
    put("singer", singer)
    put("source", source)
    put("songmid", songmid)
    put("albumName", albumName)
    put("img", img)
    albumId?.takeIf { it.isNotBlank() }?.let { id -> put("albumId", id) }
    intervalSec?.takeIf { it > 0 }?.let { sec -> put("interval", sec.toMinSecText()) }
    putJsonObject("typeUrl") { typeUrl.forEach { (type, url) -> put(type, url) } }
    putJsonArray("types") { types.forEach { type -> addJsonObject { put("type", type.type); put("size", type.size) } } }
    putJsonArray("_types") { types.forEach { type -> addJsonObject { put("type", type.type); put("size", type.size) } } }
}.toString()

private fun Long.toMinSecText(): String =
    "${(this / 60).toString().padStart(2, '0')}:${(this % 60).toString().padStart(2, '0')}"
