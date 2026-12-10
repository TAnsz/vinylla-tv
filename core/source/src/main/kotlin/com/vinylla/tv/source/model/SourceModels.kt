package com.vinylla.tv.source.model

/**
 * 音源信息：来自脚本 send('inited', { sources, ... }) 的注册结果。
 * 字段对齐 lx-music-mobile 自定义源规范（kw/kg/tx/wy/mg/local 白名单）。
 */
data class SourceInfo(
    /** 应用内唯一 id（导入时生成） */
    val id: String,
    /** 脚本自报名称/版本/作者（currentScriptInfo + inited 数据） */
    val name: String,
    val version: String,
    val author: String,
    val description: String = "",
    /** 脚本注册的源白名单：kw / kg / tx / wy / mg / local */
    val registeredSources: List<String> = emptyList(),
    /** 用户是否启用 */
    val enabled: Boolean = true,
    /** 自检结果：null=未自检 */
    val checkResult: CheckResult? = null,
)

/** 自检结果：可用 / 失败原因原样透出（脚本自带错误不吞）。 */
data class CheckResult(
    val ok: Boolean,
    /** 失败原因原文（脚本 throw 的 message 或宿主错误），成功为 null */
    val errorMessage: String? = null,
    val checkedAtMs: Long = 0,
)

/** musicUrl 请求入参：脚本 on('request') 的 { source, action, info }。 */
data class MusicUrlRequest(
    val sourceId: String,
    /** kw/kg/tx/wy/mg/local */
    val source: String,
    /** 目前只有 musicUrl（local 源另有 lyric/pic） */
    val action: String,
    /** 歌曲信息（lx musicInfo 旧格式 JSON 串，原样透传给脚本） */
    val info: String,
    /** 期望音质（128k/320k/flac/flac24bit...） */
    val quality: String = "",
)

/** musicUrl 结果：脚本 Promise resolve 的对象。 */
data class MusicUrlResult(
    val code: Int,
    val url: String = "",
    val lyric: String? = null,
    val quality: String? = null,
    val type: String? = null,
    val size: Long? = null,
    val headers: Map<String, String> = emptyMap(),
    /** 失败时脚本/宿主的原始消息 */
    val message: String? = null,
)

/** 沙箱日志级别（自检页展示用）。 */
data class SandboxLog(val level: String, val message: String)