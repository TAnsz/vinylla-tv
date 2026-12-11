package com.vinylla.tv.metadata.model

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
