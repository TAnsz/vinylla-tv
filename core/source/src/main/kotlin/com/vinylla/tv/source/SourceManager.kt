package com.vinylla.tv.source

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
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
import java.util.concurrent.ConcurrentHashMap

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

    /**
     * 正在懒加载引擎的音源 id 集合（增补字段，不算改冻结四接口签名）。
     * 界面读它给「正在加载音源…」信号：首次点歌时脚本可能要从远端拉本体，
     * 这段耗时可到十几秒，不能没有任何提示。
     */
    private val _engineLoading = MutableStateFlow<Set<String>>(emptySet())
    val engineLoading: StateFlow<Set<String>> = _engineLoading.asStateFlow()

    private val mutex = Mutex()
    /**
     * 每个已加载音源一个引擎实例（QuickJS 单源单上下文，对齐 lx-music-mobile）。
     * 用 ConcurrentHashMap：取址快路径会在锁外读它，并发 put/get 不能踩坏 HashMap。
     */
    private val engines = ConcurrentHashMap<String, SourceEngine>()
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
        // 读字节失败与下面的导入失败走同一套「落日志 + 落 lastImportError」口径
        val code = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        } catch (e: Exception) {
            return@withContext importFailure(e, null, null)
        }
        if (code == null) {
            return@withContext importFailure(IllegalArgumentException("无法读取音源文件"), null, null)
        }
        // 显示名：用户所选文件的 DISPLAY_NAME（去掉 .js），取不到用文件名 stem 兜底。
        // UUID 只作 id，绝不当显示名——否则列表里认不出是哪条音源。
        importCode(code, queryDisplayName(uri))
    }

    /**
     * 局域网导入的内部入口（不属冻结四接口，仅本模块的 LocalImportServer 使用）：
     * 手机上传的脚本已落成 app 私有目录的临时文件，这里读出文本后走与 [import]
     * **同一个** [importCode] 主流程，不另写一套导入。
     */
    internal suspend fun importFile(file: File, displayName: String? = null): Result<SourceInfo> =
        withContext(Dispatchers.IO) {
            val code = try {
                file.readText()
            } catch (e: Exception) {
                return@withContext importFailure(e, null, displayName)
            }
            importCode(code, displayName ?: file.nameWithoutExtension)
        }

    /**
     * 导入共用主流程：生成 id → 落 sources/<id>.js → 加载引擎并等 inited →
     * 更新 sources + 持久化 + 清空 lastImportError；失败原因原样保留。
     */
    private suspend fun importCode(code: String, displayName: String?): Result<SourceInfo> {
        var id: String? = null
        var name: String? = displayName
        try {
            val newId = UUID.randomUUID().toString()
            id = newId
            val file = File(context.filesDir, "sources/$newId.js")
            file.parentFile?.mkdirs()
            file.writeText(code)
            val display = displayName ?: file.nameWithoutExtension
            name = display
            val info = mutex.withLock { loadEngine(newId, file, code, display) }
            _sources.update { it + info }
            store.save(_sources.value)
            _lastImportError.value = null
            Log.i(TAG, "import 成功: id=$newId name=${info.name} sources.size=${_sources.value.size} " +
                "store=${store.count()} ok=true")
            return Result.success(info)
        } catch (e: Exception) {
            return importFailure(e, id, name)
        }
    }

    /** 导入失败的统一出口：原文进 lastImportError + 固定 TAG 落日志。 */
    private fun importFailure(e: Exception, id: String?, displayName: String?): Result<SourceInfo> {
        val msg = e.message ?: e.javaClass.simpleName
        _lastImportError.value = msg
        Log.w(TAG, "import 失败: id=${id ?: "-"} name=${displayName ?: "-"} " +
            "sources.size=${_sources.value.size} store=${store.count()} ok=false errorMessage=$msg")
        return Result.failure(e)
    }

    /**
     * 取用户所选文件的显示名（ContentResolver 的 DISPLAY_NAME，如「野草音源（…）.js」），
     * 去掉扩展名后返回；取不到或为空返回 null，由调用方用文件名 stem 兜底。
     */
    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
                } else null
            }
    } catch (_: Exception) {
        null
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
        if (info == null) {
            val r = CheckResult(ok = false, errorMessage = "音源不存在", checkedAtMs = now())
            Log.w(TAG, checkLog(id, null, r))
            return@withContext r
        }
        val file = File(context.filesDir, "sources/$id.js")
        if (!file.exists()) {
            val r = CheckResult(ok = false, errorMessage = "脚本文件缺失", checkedAtMs = now())
            Log.w(TAG, checkLog(id, info.name, r))
            return@withContext r
        }
        val result = mutex.withLock {
            // destroy 抛异常不能把整个 check 变成失败：吞掉销毁异常，继续重建
            try { engines.remove(id)?.destroy() } catch (_: Exception) {}
            val r = checkEngine(id, file, file.readText(), info.name)
            _sources.update { list -> list.map { if (it.id == id) it.copy(checkResult = r) else it } }
            store.save(_sources.value)
            r
        }
        Log.i(TAG, checkLog(id, info.name, result))
        result
    }

    /** check 结束的一行取证日志：id / name / sources.size / store 条数 / ok / errorMessage 原文。 */
    private fun checkLog(id: String, name: String?, r: CheckResult): String =
        "check 结束: id=$id name=${name ?: "-"} sources.size=${_sources.value.size} " +
            "store=${store.count()} ok=${r.ok} errorMessage=${r.errorMessage ?: ""}"

    /**
     * 请求播放地址：走指定音源引擎的 musicUrl。
     *
     * 引擎懒加载（根因修复）：引擎原只在 import / check 里创建，而 [init] 只从磁盘
     * 读列表、[setEnabled] 只改列表，都不建引擎。于是「导入成功后进程重启」或
     * 「点歌取到的是磁盘上的旧条目」时 engines 为空，旧实现直接返回 -1/音源未加载。
     * 现在引擎缺失时按 filesDir/sources/<id>.js 现场重建，再取地址。
     *
     * 并发：只在建引擎时持 mutex，锁内双检 engines，同一音源不会被重复建；
     * 真正的 musicUrl 请求在锁外执行，不挡 import / check。
     * ANR：整体在 Dispatchers.IO 上，加载走 latch 等待（最长 [LOAD_TIMEOUT_SECONDS]s），
     * 主线程不会被阻塞；加载期间 [engineLoading] 带 id，界面据此显示加载态。
     */
    suspend fun requestMusicUrl(sourceId: String, request: MusicUrlRequest): MusicUrlResult =
        withContext(Dispatchers.IO) {
            // 快路径：引擎已在，直接取址（不排队）
            engines[sourceId]?.let { return@withContext it.requestMusicUrl(request) }

            // 慢路径：懒加载。找不到条目 → 无可用音源；脚本文件丢失 → 明确报缺失，不伪装成「未加载」
            val info = _sources.value.firstOrNull { it.id == sourceId }
                ?: return@withContext MusicUrlResult(code = -1, message = "无可用音源")
            val file = File(context.filesDir, "sources/$sourceId.js")
            if (!file.exists()) {
                Log.w(TAG, "requestMusicUrl 失败: id=$sourceId name=${info.name} ok=false errorMessage=脚本文件缺失")
                return@withContext MusicUrlResult(code = -1, message = "脚本文件缺失")
            }

            _engineLoading.update { it + sourceId }
            try {
                val (engine, loadError) = mutex.withLock {
                    // 双检：等锁期间可能已有别的协程建好了同一引擎，避免重复建
                    engines[sourceId]?.let { it to null } ?: try {
                        val loaded = loadEngine(sourceId, file, file.readText(), info.name)
                        Log.i(TAG, "懒加载引擎成功: id=$sourceId name=${loaded.name}")
                        engines[sourceId] to null
                    } catch (e: Exception) {
                        // 失败原因原文透出（loadEngine 抛的就是脚本/宿主错误或「自检超时」）
                        null to (e.message ?: e.javaClass.simpleName)
                    }
                }
                if (engine == null) {
                    val msg = loadError ?: "音源加载失败"
                    Log.w(TAG, "requestMusicUrl 失败: id=$sourceId name=${info.name} ok=false errorMessage=$msg")
                    return@withContext MusicUrlResult(code = -1, message = msg)
                }
                engine.requestMusicUrl(request)
            } finally {
                _engineLoading.update { it - sourceId }
            }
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
        /** 固定 TAG：真机取证只按这个 TAG 抓 import/check 的结论行。 */
        private const val TAG = "SourceManager"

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
