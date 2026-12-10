package com.vinylla.tv.source

import com.vinylla.tv.source.model.MusicUrlRequest
import com.vinylla.tv.source.model.MusicUrlResult
import com.vinylla.tv.source.model.SandboxLog
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.flow.SharedFlow

/**
 * 音源脚本引擎抽象：可换实现（QuickJS 首选，WebView 只作兜底不进本期）。
 * 宿主契约照抄 lx-music-mobile：脚本经 lx.send('inited', ...) 注册源，
 * lx.on('request') 按需回调 musicUrl；lx.request 走宿主代理（OkHttp）。
 */
interface SourceEngine {

    /**
     * 加载并执行音源脚本。成功时 [onInited] 收到注册结果；
     * 脚本自身抛错原样通过 [onError] 透出（不吞）。
     * 本方法同步执行在引擎线程上，调用方自行调度。
     */
    fun loadScript(
        scriptCode: String,
        scriptName: String,
        onInited: (SourceInfo) -> Unit,
        onError: (String) -> Unit,
    )

    /**
     * 向脚本发起一次 musicUrl 请求（对应 lx.on('request') 回调）。
     * 同步阻塞直到脚本 Promise settle 或超时。
     */
    suspend fun requestMusicUrl(request: MusicUrlRequest): MusicUrlResult

    /** 脚本 console 输出（自检页展示）。 */
    val logs: SharedFlow<SandboxLog>

    /** 销毁引擎，释放 JS 上下文。之后不可再用。 */
    fun destroy()
}