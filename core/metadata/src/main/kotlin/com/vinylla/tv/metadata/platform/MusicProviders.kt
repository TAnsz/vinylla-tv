package com.vinylla.tv.metadata.platform

import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.kg.KgProvider
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.mg.MgProvider
import com.vinylla.tv.metadata.tx.TxProvider
import com.vinylla.tv.metadata.wy.WyProvider

/** 平台 + 对应 provider（未支持的平台 provider 为 null，UI 据此置灰）。 */
data class ProviderEntry(
    val platform: Platform,
    val provider: MusicProvider?,
) {
    val supported: Boolean get() = provider != null
}

/**
 * 平台 → provider 的唯一入口。
 *
 * provider 无状态，进程内单例复用：避免每次切平台都重新建 OkHttpClient。
 * 新增平台只在这里加一个分支 + [Platform] 加一个枚举项。
 */
object MusicProviders {

    private val kw: MusicProvider by lazy { KwProvider() }

    private val tx: MusicProvider by lazy { TxProvider() }

    private val kg: MusicProvider by lazy { KgProvider() }

    private val wy: MusicProvider by lazy { WyProvider() }

    private val mg: MusicProvider by lazy { MgProvider() }

    /** 未支持的平台返回 null，调用方不得把 null 当「无数据」处理。 */
    fun of(platform: Platform): MusicProvider? = when (platform) {
        Platform.KW -> kw
        Platform.TX -> tx
        Platform.KG -> kg
        Platform.WY -> wy
        Platform.MG -> mg
    }

    /** 按 [Platform.id] 取 provider；未知 id 返回 null。 */
    fun ofId(id: String?): MusicProvider? = Platform.fromId(id)?.let { of(it) }

    /** 设置页列表用：按枚举顺序给出全部平台，未支持的也在列表里（置灰）。 */
    fun items(): List<ProviderEntry> = Platform.entries.map { ProviderEntry(it, of(it)) }
}
