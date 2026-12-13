package com.vinylla.tv.metadata.model

import com.vinylla.tv.player.model.MusicQuality
import com.vinylla.tv.player.model.Track
import kotlinx.serialization.Serializable

/**
 * 音质档。
 *
 * [size] 是展示用文本（如 `3.19 MiB`）。部分榜单接口只给可用的档位、不给每档字节数
 * （典型：酷我 `kbangserver` 的 `formats`），这时 [size] 是**空字符串**，界面不要渲染空串。
 */
@Serializable
data class MusicType(val type: String, val size: String)

data class MusicMetadata(
    val source: String,
    val songmid: String,
    val name: String,
    val singer: String,
    val albumName: String,
    val albumId: String? = null,
    val intervalSec: Long? = null,
    val img: String = "",
    val types: List<MusicType> = emptyList(),
    val typeUrl: Map<String, String> = emptyMap(),
    val hash: String? = null,
    val strMediaMid: String? = null,
    val copyrightId: String? = null,
    val lrcUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

val MusicMetadata.lxId: String get() = "${source}_${songmid}"

/**
 * 元数据 → 播放曲目：全链路唯一的转换点（feature 层不再自造曲目模型）。
 *
 * 字段逐个直译，只做类型映射 `MusicType.size`（非空）→ `MusicQuality.size`（可空）。
 * `interval` 留空：秒 → mm:ss 的格式化归界面，元数据侧只透传原始秒数 [intervalSec]。
 * `url` / `headers` 留空：取址阶段（resolvePlayback）拿到播放地址与请求头后再回填。
 */
fun MusicMetadata.toTrack(): Track = Track(
    songmid = songmid,
    name = name,
    singer = singer,
    source = source,
    interval = null,
    intervalSec = intervalSec,
    albumName = albumName,
    albumId = albumId,
    img = img,
    types = types.map { MusicQuality(type = it.type, size = it.size) },
    typeUrl = typeUrl,
    hash = hash,
    strMediaMid = strMediaMid,
    copyrightId = copyrightId,
    lrcUrl = lrcUrl,
    url = "",
    headers = emptyMap(),
)
