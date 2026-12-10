package com.vinylla.tv.source

import android.content.Context
import android.net.Uri
import com.vinylla.tv.source.model.CheckResult
import com.vinylla.tv.source.model.MusicUrlRequest
import com.vinylla.tv.source.model.MusicUrlResult
import com.vinylla.tv.source.model.SourceInfo
import com.vinylla.tv.source.quickjs.QuickJSSourceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * 音源管理器：四接口落地（总管冻结的契约）。
 * - sources: StateFlow<List<SourceInfo>>
 * - import(uri): suspend，从 app 私有目录导入音源脚本
 * - setEnabled(id) / remove(id)
 * - check(id): suspend，单源自检，失败原因原样透出
 *
 * 音源脚本绝不进仓库/APK：只从用户导入的文件读取，存 app 私有目录。
 */
class SourceManager private constructor(private val context: Context) {

    private val _sources = MutableStateFlow<List<SourceInfo>>(emptyList())
    val sources: StateFlow<List<SourceInfo>> = _sources.asStateFlow()

    private val mutex = Mutex()
    /** 每个已加载音源一个引擎实例（QuickJS 单源单上下文，对齐 lx-music-mobile）。 */
    private val engines = mutableMapOf<String, SourceEngine>()
    /** 脚本文件 → SourceInfo 的持久化映射（存 app 私有目录 sources.json）。 */
    private val store = SourceStore(context)

    init {
        _sources.value = store.load()
    }

    /** 导入音源脚本：读文件 → 存私有目录 → 加载引擎 → 注册 SourceInfo。 */
    suspend fun import(uri: Uri): Result<SourceInfo> = mutex.withLock {
        try {
            val code = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: return Result.failure(IllegalArgumentException("无法读取音源文件"))
            val id = UUID.randomUUID().toString()
            val file = File(context.filesDir, "sources/$id.js")
            file.parentFile?.mkdirs()
            file.writeText(code)
            val name = file.nameWithoutExtension
            val info = loadEngine(id, file, code, name)
            _sources.update { it + info }
            store.save(_sources.value)
            Result.success(info)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 启用/停用音源。 */
    suspend fun setEnabled(id: String, enabled: Boolean) = mutex.withLock {
        _sources.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
        store.save(_sources.value)
    }

    /** 移除音源：销毁引擎、删文件、更新列表。 */
    suspend fun remove(id: String) = mutex.withLock {
        engines.remove(id)?.destroy()
        File(context.filesDir, "sources/$id.js").delete()
        _sources.update { list -> list.filter { it.id != id } }
        store.save(_sources.value)
    }

    /** 单源自检：加载脚本并触发一次 inited，失败原因原样透出。 */
    suspend fun check(id: String): CheckResult {
        val info = _sources.value.find { it.id == id }
            ?: return CheckResult(ok = false, errorMessage = "音源不存在", checkedAtMs = now())
        val file = File(context.filesDir, "sources/$id.js")
        if (!file.exists()) return CheckResult(ok = false, errorMessage = "脚本文件缺失", checkedAtMs = now())
        return mutex.withLock {
            // destroy 抛异常不能把整个 check 变成失败：吞掉销毁异常，继续重建
            try { engines.remove(id)?.destroy() } catch (_: Exception) {}
            val result = checkEngine(id, file, file.readText(), info.name)
            _sources.update { list -> list.map { if (it.id == id) it.copy(checkResult = result) else it } }
            store.save(_sources.value)
            result
        }
    }

    /** 请求播放地址：走指定音源引擎的 musicUrl。 */
    suspend fun requestMusicUrl(sourceId: String, request: MusicUrlRequest): MusicUrlResult {
        val engine = engines[sourceId] ?: return MusicUrlResult(code = -1, message = "音源未加载")
        return engine.requestMusicUrl(request)
    }

    private fun loadEngine(id: String, file: File, code: String, name: String): SourceInfo {
        val engine = QuickJSSourceEngine()
        engines[id] = engine
        val (info, error) = loadEngineOnce(engine, code, name)
        // 加载失败：销毁这次建到一半的引擎，别把坏实例留在 engines 里
        if (info == null) {
            engines.remove(id)
            try { engine.destroy() } catch (_: Exception) {}
        }
        return info?.copy(id = id) ?: throw IllegalStateException(error)
    }

    private fun checkEngine(id: String, file: File, code: String, name: String): CheckResult {
        val engine = QuickJSSourceEngine()
        engines[id] = engine
        val (info, error) = loadEngineOnce(engine, code, name)
        return if (info != null) CheckResult(ok = true, checkedAtMs = now())
        // error 一定是脚本/宿主原文（loadEngineOnce 超时时给「自检超时」），不吞不改写
        else CheckResult(ok = false, errorMessage = error, checkedAtMs = now())
    }

    /**
     * 加载一次脚本并等 inited。超时文案明确为「自检超时」——野草源运行时
     * 要从 registry.npmjs.org 拉脚本体，网络慢时 10 秒可能不够，但必须报超时
     * 而不是退化成「未知错误」。
     */
    private fun loadEngineOnce(engine: QuickJSSourceEngine, code: String, name: String): Pair<SourceInfo?, String> {
        var info: SourceInfo? = null
        var error: String? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        engine.loadScript(
            code, name,
            { loaded -> info = loaded; latch.countDown() },
            { e -> error = e; latch.countDown() },
        )
        val completed = latch.await(LOAD_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
        return if (!completed && info == null && error == null) {
            null to "自检超时（${LOAD_TIMEOUT_SECONDS}s）：脚本未在限时内完成加载或注册"
        } else {
            info to (error ?: "未知错误")
        }
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        /** 加载/inited 等待上限。野草源运行时联网拉 npmjs 脚本体，慢网下可能超 10 秒。 */
        private const val LOAD_TIMEOUT_SECONDS = 10L

        @Volatile
        private var instance: SourceManager? = null

        fun get(context: Context): SourceManager = instance ?: synchronized(this) {
            instance ?: SourceManager(context.applicationContext).also { instance = it }
        }
    }
}
