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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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

    /**
     * 最近一次 import 失败原因原文（脚本/宿主错误，不吞不改写）。
     * 成功 import 或下次失败时覆盖；进程生命周期内保留。界面读它显示导入失败提示。
     */
    private val _lastImportError = MutableStateFlow<String?>(null)
    val lastImportError: StateFlow<String?> = _lastImportError.asStateFlow()

    private val mutex = Mutex()
    /** 每个已加载音源一个引擎实例（QuickJS 单源单上下文，对齐 lx-music-mobile）。 */
    private val engines = mutableMapOf<String, SourceEngine>()
    /** 脚本文件 → SourceInfo 的持久化映射（存 app 私有目录 sources.json）。 */
    private val store = SourceStore(context)

    init {
        _sources.value = store.load()
    }

    /**
     * 导入音源脚本：读文件 → 存私有目录 → 加载引擎 → 注册 SourceInfo。
     * 加载在 Dispatchers.IO 上执行（latch 等待不阻塞主线程）；失败原因同时
     * 写入 [lastImportError] 供界面读取，不吞不改写。
     */
    suspend fun import(uri: Uri): Result<SourceInfo> = withContext(Dispatchers.IO) {
        try {
            val code = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            if (code == null) {
                _lastImportError.value = "无法读取音源文件"
                return@withContext Result.failure(IllegalArgumentException("无法读取音源文件"))
            }
            val id = UUID.randomUUID().toString()
            val file = File(context.filesDir, "sources/$id.js")
            file.parentFile?.mkdirs()
            file.writeText(code)
            // 名字用脚本自报的（initedInfo.name，lx_setup 传入的 name 参数），不用文件名 stem
            val info = mutex.withLock { loadEngine(id, file, code, file.nameWithoutExtension) }
            _sources.update { it + info }
            store.save(_sources.value)
            _lastImportError.value = null
            Result.success(info)
        } catch (e: Exception) {
            _lastImportError.value = e.message ?: e.javaClass.simpleName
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

    /**
     * 单源自检：加载脚本并触发一次 inited，失败原因原样透出。
     * 返回 [CheckResult]（ok + errorMessage 原文），加载在 Dispatchers.IO 上执行。
     */
    suspend fun check(id: String): CheckResult = withContext(Dispatchers.IO) {
        val info = _sources.value.find { it.id == id }
            ?: return@withContext CheckResult(ok = false, errorMessage = "音源不存在", checkedAtMs = now())
        val file = File(context.filesDir, "sources/$id.js")
        if (!file.exists()) return@withContext CheckResult(ok = false, errorMessage = "脚本文件缺失", checkedAtMs = now())
        mutex.withLock {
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
        engine.logDir = File(context.filesDir, "logs").absolutePath
        engines[id] = engine
        val (info, error) = loadEngineOnce(engine, code, name)
        // 加载失败：销毁这次建到一半的引擎，别把坏实例留在 engines 里
        if (info == null) {
            engines.remove(id)
            try { engine.destroy() } catch (_: Exception) {}
        }
        // name 用脚本自报的（inited 数据里的 name），文件名只是兜底
        return info?.copy(id = id, name = info.name.ifEmpty { name })
            ?: throw IllegalStateException(error)
    }

    private fun checkEngine(id: String, file: File, code: String, name: String): CheckResult {
        val engine = QuickJSSourceEngine()
        engine.logDir = File(context.filesDir, "logs").absolutePath
        engines[id] = engine
        val (info, error) = loadEngineOnce(engine, code, name)
        return if (info != null) CheckResult(ok = true, checkedAtMs = now())
        // error 一定是脚本/宿主原文（loadEngineOnce 超时时给「自检超时」），不吞不改写
        else CheckResult(ok = false, errorMessage = error, checkedAtMs = now())
    }

    /**
     * 加载一次脚本并等 inited。
     *
     * 超时出处（总管拍板 12-10）：lx-music-mobile 宿主**没有** inited 超时——
     * QuickJS.java loadScript 同步 evaluate、init 事件驱动（callNative 收 init 置
     * inited，失败靠 callJS catch 发 INIT_FAILED）；宿主→脚本 musicUrl 请求是 20s
     * （src/core/init/userApi/index.ts L52-57 BackgroundTimer.setTimeout 20_000）。
     * 我们取 30s 是放宽版：野草源这类源运行时先从 registry.npmjs.org 拉脚本体、
     * 再发自己的请求（脚本侧默认 13s，src/core/init/userApi/request.js L74），
     * 两级叠加 20s 不够，30s = 20s + 10s 余量。超时明确报「自检超时」，不退化成
     * 「未知错误」。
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
            val msg = "自检超时（${LOAD_TIMEOUT_SECONDS}s）：脚本未在限时内完成加载或注册"
            // 超时必落盘（总管第①条）：引擎内 postDelayed 兜底与本 latch 几乎同时到期，
            // latch 先到时 destroy→quitSafely 会丢弃引擎侧超时消息（真机实证：超时行
            // 从未进 import.log）。这里同步写原因 + console 尾部，保证超时一定有原文。
            engine.reportFailure(msg)
            null to msg
        } else {
            info to (error ?: "未知错误")
        }
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        /**
         * 加载/inited 等待上限 30s。出处见 loadEngineOnce 注释：lx 宿主无 inited
         * 超时、musicUrl 20s，30s 为覆盖「拉远端脚本再请求」两级的放宽版。
         */
        private const val LOAD_TIMEOUT_SECONDS = 30L

        @Volatile
        private var instance: SourceManager? = null

        fun get(context: Context): SourceManager = instance ?: synchronized(this) {
            instance ?: SourceManager(context.applicationContext).also { instance = it }
        }
    }
}
