package com.vinylla.tv.platform

import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.model.ProviderResult
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.tx.TxProvider
import com.vinylla.tv.metadata.platform.Platform

/**
 * 平台 → provider 的唯一映射，app 层只从这里拿 provider，
 * 不在业务代码里散落 `KwProvider()` / `TxProvider()` 的构造。
 *
 * `supported=false` 的平台不注册（置灰项不该进这条链路）。
 * toplists / toplistSongs 走 provider 默认实现（Unsupported），各 provider 自行 override。
 * 注意：toplists/toplistSongs 用 runBlocking 包装，调用方须在协程里用（UI 侧本来就是 suspend 调用点）。
 */
object PlatformWiring {

    fun of(p: Platform): MusicProvider? = when (p) {
        Platform.KW -> KwProvider()
        Platform.TX -> TxProvider()
        Platform.KG, Platform.WY, Platform.MG -> null
    }

    /** 排行榜：榜单元数据来源。未支持平台返回 null（UI 不进这条链路）。 */
    suspend fun toplists(p: Platform): ProviderResult<List<ToplistSummary>>? =
        of(p)?.toplists()

    /** 排行榜：榜单曲目来源。 */
    suspend fun toplistSongs(p: Platform, id: String, page: Int = 1): ProviderResult<List<MusicMetadata>>? =
        of(p)?.toplistSongs(id, page)
}

