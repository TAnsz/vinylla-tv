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
            engines.remove(id)?.destroy()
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
        var info: SourceInfo? = null
        var error: String? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        engine.loadScript(code, name, { loaded -> info = loaded; latch.countDown() }, { e -> error = e; latch.countDown() })
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return info?.copy(id = id) ?: throw IllegalStateException(error ?: "音源加载失败")
    }

    private fun checkEngine(id: String, file: File, code: String, name: String): CheckResult {
        val engine = QuickJSSourceEngine()
        engines[id] = engine
        var info: SourceInfo? = null
        var error: String? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        engine.loadScript(code, name, { loaded -> info = loaded; latch.countDown() }, { e -> error = e; latch.countDown() })
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return if (info != null) CheckResult(ok = true, checkedAtMs = now())
        else CheckResult(ok = false, errorMessage = error ?: "未知错误", checkedAtMs = now())
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        @Volatile
        private var instance: SourceManager? = null

        fun get(context: Context): SourceManager = instance ?: synchronized(this) {
            instance ?: SourceManager(context.applicationContext).also { instance = it }
        }
    }
}
