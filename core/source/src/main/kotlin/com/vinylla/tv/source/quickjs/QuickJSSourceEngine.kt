package com.vinylla.tv.source.quickjs

import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import android.util.Log
import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.JSFunction
import com.whl.quickjs.wrapper.JSObject
import com.whl.quickjs.wrapper.QuickJSContext
import com.whl.quickjs.wrapper.QuickJSException
import com.vinylla.tv.source.SourceEngine
import com.vinylla.tv.source.model.MusicUrlRequest
import com.vinylla.tv.source.model.MusicUrlResult
import com.vinylla.tv.source.model.PlayableUrl
import com.vinylla.tv.source.model.SandboxLog
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * QuickJS 引擎实现：照抄 lx-music-mobile 的 userApi 方案
 * （参考树 android/app/src/main/java/cn/toside/music/mobile/userApi/QuickJS.java +
 *  assets/script/user-api-preload.js，Apache-2.0）。
 *
 * 要点：
 * - 每个音源一个独立 HandlerThread + 一个 QuickJSContext（QuickJS 要求同线程访问）；
 * - 宿主向 JS 注入 __lx_native_call__（带 UUID key 鉴权）与 utils 原生函数；
 * - preload 脚本构造 globalThis.lx（request/send/on/utils/env/currentScriptInfo）；
 * - lx.request 走宿主 OkHttp 代理：JS 线程发起 → IO 线程执行 → 回 JS 线程回调；
 * - 不做 eval/明文流量限制（野草源需运行时 eval 远端脚本、含 http 端点）；
 * - 脚本自身报错原样透出，不吞。
 */
class QuickJSSourceEngine : SourceEngine {

    private val thread = HandlerThread("LxSourceJS").apply { start() }
    private val jsHandler = Handler(thread.looper)
    private val ioExecutor = Executors.newCachedThreadPool()
    private val _logs = MutableSharedFlow<SandboxLog>(extraBufferCapacity = 64)
    override val logs: SharedFlow<SandboxLog> = _logs.asSharedFlow()

    private var context: QuickJSContext? = null
    private val securityKey = UUID.randomUUID().toString()
    // 脚本 lx.request 的回调存在 JS 侧 callbacks Map（preload 内），
    // 宿主经 __lx_request_callback__(id, resultJson) 回调，Kotlin 侧无需持有引用。

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        // 野草源含 http:// 端点：不一刀切禁明文（app 侧 usesCleartextTraffic 由联调在 manifest 处理）
        .build()

    private var initedInfo: SourceInfo? = null
    private var loadError: String? = null
    // loadScript 的 onInited 回调存根：handleNativeCall 的 "inited" 分支在 JS 线程
    // 上执行，拿不到 loadScript 的形参，必须经字段转交（对齐 lx：init 事件即就绪信号，
    // QuickJS.java callNative("init") 收到后立即通知上层，不存在「只记状态不通知」）。
    private var initedCallback: ((SourceInfo) -> Unit)? = null
    private var requestHandler: JSFunction? = null
    /**
     * 本次 musicUrl 请求的音质。parseMusicUrlResult 只拿到脚本的返回值，
     * 拿不到请求参数；而部分脚本 resolve 的是裸 URL 字符串（没有 quality 字段），
     * 兜底时用它填 quality，所以在 requestMusicUrl 里记一份。
     */
    @Volatile private var currentRequestQuality: String? = null
    /** 脚本 console 最近若干行（落盘日志用，失败时随超时原文一起写进 import.log）。 */
    private val consoleTail = ArrayDeque<Pair<String, String>>()
    /** 落盘日志文件：app 私有目录 logs/import.log，追加写。下次失败不用赌 logcat。 */
    private var logFile: File? = null

    // ---- SourceEngine 实现 ----

    override fun loadScript(
        scriptCode: String,
        scriptName: String,
        onInited: (SourceInfo) -> Unit,
        onError: (String) -> Unit,
    ) {
        logFile = File(logDir, "import.log").also { it.parentFile?.mkdirs() }
        log("==== loadScript 开始: $scriptName (${scriptCode.length} chars) ====")
        initedCallback = onInited
        jsHandler.post {
            try {
                QuickJSLoader.init()
                val ctx = QuickJSContext.create()
                context = ctx
                ctx.setConsole(object : QuickJSContext.Console {
                    override fun log(info: String) { emitLog("log", info) }
                    override fun info(info: String) { emitLog("info", info) }
                    override fun warn(info: String) { emitLog("warn", info) }
                    override fun error(info: String) { emitLog("error", info) }
                })
                injectNative(ctx)
                ctx.evaluate(PRELOAD_SCRIPT, "user-api-preload.js")
                log("preload evaluate OK")
                // preload 只定义 lx_setup；由 Kotlin 显式传入本引擎的 key 与脚本信息执行
                ctx.evaluate(
                    "lx_setup(${quote(securityKey)}, ${quote(scriptInfoJson(scriptName))})",
                    "lx-setup.js",
                )
                log("lx_setup OK")
                ctx.evaluate(scriptCode, scriptName)
                log("脚本本体 evaluate 完成（未抛异常）")
                // 脚本顶层执行完，inited 可能已异步到达：脚本经 send('inited') 回调
                // onInited；若顶层执行完且从未到达，30s 后报「未注册」（INIT_WAIT_MS
                // 出处见常量注释：lx 宿主无 inited 超时，30s 是覆盖野草源两级请求的放宽版）。
                if (initedInfo == null && loadError == null) {
                    jsHandler.postDelayed({
                        if (initedInfo == null && loadError == null) {
                            log("超时：${INIT_WAIT_MS}ms 内未收到 inited 也无错误")
                            logConsoleTail()
                            onError("脚本未调用 lx.send('inited') 注册音源")
                        }
                    }, INIT_WAIT_MS)
                }
                // 顶层执行阶段已拿到脚本自带错误（throw / inited 带 error）：立即透出，
                // 不等 30 秒兜底，也不被「未注册」文案覆盖。
                loadError?.let { onError(it) }
            } catch (e: Throwable) {
                // 脚本自身错误原样透出
                val msg = e.message ?: e.javaClass.simpleName
                // 例外：脚本已 send('inited') 注册成功之后，异步 promise 的拒绝不是致命错误
                // （野草源 init 里并行请求 registry，某个 Promise 尾部 reject 会被 QuickJS
                // 包装成 UnhandledPromiseRejectionException 抛出）。这种情况只记 warn：
                // 不写 loadError、不回调 onError，导入照常成功、列表项和落盘记录都不回滚。
                // inited 之前就拒绝的仍按失败处理（音源没注册上，留着也没用），
                // 未注册的兜底仍是 INIT_WAIT_MS 的 30s，不调大也不重试。
                if (initedInfo != null && isPromiseRejection(e)) {
                    log("inited 之后脚本 promise 拒绝（非致命，已忽略）: $msg")
                    logConsoleTail()
                    emitLog("warn", "脚本 promise 拒绝（inited 之后，非致命）: $msg")
                    return@post
                }
                loadError = msg
                emitLog("error", msg)
                log("脚本本体 evaluate 抛异常: $msg")
                logConsoleTail()
                onError(msg)
            }
        }
    }

    override suspend fun requestMusicUrl(request: MusicUrlRequest): MusicUrlResult {
        val ctx = context ?: return MusicUrlResult(code = -1, message = "engine not loaded")

        val deferred = CompletableDeferred<MusicUrlResult>()
        // 记一份本次请求的音质：脚本 resolve 裸 URL 时没有 quality 字段，
        // parseMusicUrlResult 的兜底用它填（那边只拿得到脚本的返回值）。
        currentRequestQuality = request.quality
        // 在 JS 线程上调用脚本的 request 处理器，并把 resolve/reject 桥到 deferred
        jsHandler.post {
            try {
                val handler = requestHandler ?: run {
                    deferred.complete(MusicUrlResult(code = -1, message = "脚本未注册 request 处理器"))
                    return@post
                }
                // lx 契约：脚本按 { source, action, info } 解构，info = { type: 音质, musicInfo: 歌曲信息 }，
                // 脚本里读的是 info.musicInfo.songmid。把 musicInfo 本体直接当 info 传会得到 undefined。
                val musicInfo = runCatching { JSONObject(request.info) }.getOrElse { JSONObject() }
                val infoJson = JSONObject()
                    .put("source", request.source)
                    .put("action", request.action)
                    .put("info", JSONObject().put("type", request.quality).put("musicInfo", musicInfo))
                    .put("quality", request.quality)
                    .toString()
                installPromiseBridge(ctx, deferred)
                // 经 preload 的 __lx_native__ 调用：它负责 JSON.parse 后以对象形态
                // 交给脚本 handler（脚本按 { source, action, info } 解构），
                // Promise 结果走 __lx_resolve__/__lx_reject__ 桥回 deferred。
                val result = ctx.getGlobalObject().getJSFunction("__lx_native__")?.call(infoJson)
                when (result) {
                    is String -> if (result == "no request handler") {
                        deferred.complete(MusicUrlResult(code = -1, message = "脚本未注册 request 处理器"))
                    } else {
                        deferred.complete(parseMusicUrlResult(result))
                    }
                    is Number -> deferred.complete(MusicUrlResult(code = 200, message = result.toString()))
                    null -> { /* Promise 路径，等 bridge */ }
                    is JSObject -> {
                        val obj = ctx.stringify(result)
                        deferred.complete(parseMusicUrlResult(obj))
                    }
                    else -> {
                        deferred.complete(MusicUrlResult(code = -1, message = "脚本返回了不支持的类型: ${result?.javaClass?.simpleName}"))
                    }
                }
            } catch (e: Throwable) {
                deferred.complete(MusicUrlResult(code = -1, message = e.message ?: "JS call failed"))
            }
        }
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) { deferred.await() }
            ?: MusicUrlResult(code = -2, message = "musicUrl 请求超时(${REQUEST_TIMEOUT_MS}ms)")
    }

    override fun destroy() {
        jsHandler.post {
            try { context?.destroy() } catch (_: QuickJSException) {}
            context = null
            thread.quitSafely()
        }
        ioExecutor.shutdown()
    }

    // ---- 宿主注入（对齐 lx-music-mobile QuickJS.java 的 createEnvObj）----

    private fun injectNative(ctx: QuickJSContext) {
        val global = ctx.getGlobalObject()
        global.setProperty("__lx_key__", securityKey)

        // 主桥：脚本 → 宿主。args = [key, action, dataJson]
        global.setProperty("__lx_native_call__", JSCallFunction { args ->
            val key = args.getOrNull(0) as? String
            if (key != securityKey) return@JSCallFunction null
            val action = args.getOrNull(1) as? String ?: return@JSCallFunction null
            val data = args.getOrNull(2) as? String ?: "{}"
            handleNativeCall(ctx, action, data)
            null
        })

        // utils 原生函数（b64/md5/aes/rsa/randomBytes；zlib 与 lx 移动端一致未实现）
        global.setProperty("__lx_native_call__utils_str2b64", JSCallFunction { args ->
            try {
                Base64.encodeToString((args[0] as String).toByteArray(), Base64.NO_WRAP)
            } catch (e: Exception) { "" }
        })
        global.setProperty("__lx_native_call__utils_str2md5", JSCallFunction { args ->
            try {
                val md = MessageDigest.getInstance("MD5")
                md.digest((args[0] as String).toByteArray()).joinToString("") { "%02x".format(it) }
            } catch (e: Exception) { "" }
        })
        global.setProperty("__lx_native_call__utils_aes_encrypt", JSCallFunction { args ->
            try {
                // args = [dataBase64, mode, keyBase64, ivBase64?]；mode: aes-128-cbc / aes-128-ecb
                val data = Base64.decode(args[0] as String, Base64.NO_WRAP)
                val mode = args[1] as String
                val key = Base64.decode(args[2] as String, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(if (mode == "aes-128-cbc") "AES/CBC/PKCS5Padding" else "AES/ECB/NoPadding")
                if (mode == "aes-128-cbc") {
                    val iv = Base64.decode(args[3] as String, Base64.NO_WRAP)
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                } else {
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
                }
                Base64.encodeToString(cipher.doFinal(data), Base64.NO_WRAP)
            } catch (e: Exception) { "" }
        })
        global.setProperty("__lx_native_call__utils_rsa_encrypt", JSCallFunction { args ->
            try {
                val data = Base64.decode(args[0] as String, Base64.NO_WRAP)
                val pubKeyB64 = args[1] as String
                val keySpec = java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(
                        java.security.spec.X509EncodedKeySpec(Base64.decode(pubKeyB64, Base64.NO_WRAP))
                    )
                val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, keySpec)
                Base64.encodeToString(cipher.doFinal(data), Base64.NO_WRAP)
            } catch (e: Exception) { "" }
        })
        global.setProperty("__lx_native_call__utils_random_bytes", JSCallFunction { args ->
            val size = (args[0] as? Number)?.toInt() ?: 0
            val bytes = ByteArray(size)
            // 与 lx 移动端一致：非加密级随机
            var i = 0
            while (i < size) {
                val r = kotlin.random.Random.nextInt(0, 256).toByte()
                bytes[i++] = r
            }
            bytes
        })
        // preload 的 utils.buffer.from(x, 'base64') 需要：b64 → 字节数组
        global.setProperty("__lx_native_call__utils_b642buf", JSCallFunction { args ->
            try {
                val s = args[0] as? String ?: return@JSCallFunction "[]"
                Base64.decode(s, Base64.DEFAULT).joinToString(",", "[", "]") { it.toString() }
            } catch (e: Exception) { "[]" }
        })
    }

    private fun handleNativeCall(ctx: QuickJSContext, action: String, data: String) {
        when (action) {
            // 脚本 → 宿主：inited 注册。
            // 注意：脚本可能在 send('inited') 之前就先发了自己的提示
            // （被远程关停的源是 send('inited') 前 throw 或 send 带 error 字段），
            // 这类文案必须原样存进 loadError 透出，不能被「未注册」兜底文案覆盖。
            "inited" -> {
                try {
                    val json = JSONObject(data)
                    // 脚本自带错误提示（如「当前版本音源已关闭…」）：原样记录
                    val scriptError = json.optString("error", "").ifEmpty { null }
                        ?: json.optString("message", "").ifEmpty { null }
                    if (scriptError != null) {
                        loadError = scriptError
                        emitLog("error", scriptError)
                        log("inited 带脚本自带错误: $scriptError")
                        return
                    }
                    val sources = json.optJSONObject("sources")
                    val registered = sources?.let { s ->
                        buildList {
                            for (key in listOf("kw", "kg", "tx", "wy", "mg", "local")) {
                                val src = s.optJSONObject(key)
                                if (src != null && src.optString("type") == "music") add(key)
                            }
                        }
                    } ?: emptyList()
                    initedInfo = SourceInfo(
                        id = "",
                        name = json.optString("name", ""),
                        version = json.optString("version", ""),
                        author = json.optString("author", ""),
                        description = json.optString("description", ""),
                        registeredSources = registered,
                    )
                    log("收到 inited: name=${initedInfo?.name} sources=$registered")
                    // 收到 inited 必须回调 onInited 通知就绪（lx 口径：init 事件即就绪）。
                    // 之前只写 initedInfo 不回调，loadScript 侧永远等不到通知，
                    // 只能等 30s 兜底超时——这是导入自检超时的真 bug（真机 12-11 09:40 取证）。
                    initedInfo?.let { info -> initedCallback?.invoke(info) }
                } catch (e: Exception) {
                    loadError = "inited 数据解析失败: ${e.message}"
                    log("inited 数据解析失败: ${e.message}")
                }
            }
            // 脚本 → 宿主：HTTP 代理请求（lx.request）
            "request" -> {
                log("脚本发起 HTTP 请求: $data")
                handleScriptRequest(ctx, data)
            }
            // 脚本 → 宿主：on('request') 注册完成，取出处理器供 requestMusicUrl 调用
            "request_handler_ready" -> {
                requestHandler = ctx.getGlobalObject().getJSFunction("__lx_request_handler__")
                log("request_handler_ready：脚本已注册 on('request') 处理器")
            }
            else -> {
                emitLog("warn", "未知宿主 action: $action")
                log("未知宿主 action: $action")
            }
        }
    }

    /** lx.request 的宿主侧：IO 线程执行 OkHttp，回 JS 线程调回调。 */
    private fun handleScriptRequest(ctx: QuickJSContext, data: String) {
        val json = try { JSONObject(data) } catch (e: Exception) { return }
        val callbackId = json.optInt("callbackId", -1)
        if (callbackId < 0) return
        val rawUrl = json.optString("url", "")
        // registry.npmjs.org → registry.npmmirror.com（总管拍板 12-10；有意偏离 lx——lx 不改写 URL）：
        // 野草源 init 阶段并行 GET npmjs 与 npmmirror 的 grass-source-info/latest，
        // **两包都回才发 inited**（node harness 实证：npmjs 挂起则 inited 永不发出；
        // npmjs 3s 回则 inited 即发）。真机日志：npmjs 在国内网络挂满 30s callTimeout，
        // npmmirror 回包 1.03s 到脚本后仍在干等。npmmirror 是 npm 官方只读镜像、路径兼容。
        val url = if (rawUrl.startsWith("https://registry.npmjs.org/")) {
            val rewritten = "https://registry.npmmirror.com/" + rawUrl.removePrefix("https://registry.npmjs.org/")
            log("URL 改道: $rawUrl -> $rewritten（npmjs 国内网络挂起，总管拍板 12-10）")
            rewritten
        } else rawUrl
        val method = json.optString("method", "get").uppercase()
        val headers = json.optJSONObject("headers")
        val body = json.optString("body", "")
        val timeoutMs = json.optLong("timeout", 30_000).coerceAtMost(60_000)

        ioExecutor.execute {
            val resultJson = try {
                val builder = Request.Builder().url(url)
                headers?.let { h ->
                    h.keys().forEach { k -> builder.addHeader(k, h.optString(k, "")) }
                }
                when (method) {
                    "POST" -> builder.post(okhttp3.RequestBody.create(null, body))
                    "HEAD" -> builder.head()
                    else -> builder.get()
                }
                val resp = httpClient.newBuilder()
                    .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .build().newCall(builder.build()).execute()
                val bodyStr = resp.body?.string() ?: ""
                // 收集响应头
                val rh = JSONObject()
                for (name in resp.headers.names()) rh.put(name, resp.headers(name))
                JSONObject()
                    .put("ok", true)
                    .put("status", resp.code)
                    .put("headers", rh)
                    .put("body", bodyStr)
                    .toString()
            } catch (e: Exception) {
                JSONObject().put("ok", false).put("error", e.message ?: "request failed").toString()
            }
            // 回 JS 线程调用脚本回调。引擎可能已 destroy（线程 quit）：回包后到时
            // 丢弃，不往死 handler post（修 "sending message to a Handler on a dead thread"）。
            if (context == null) {
                emitLog("warn", "引擎已销毁，丢弃在途 HTTP 回包 (callbackId=$callbackId)")
                log("丢弃在途 HTTP 回包（引擎已销毁）callbackId=$callbackId url=$url")
                return@execute
            }
            jsHandler.post {
                try {
                    ctx.getGlobalObject().getJSFunction("__lx_request_callback__")
                        ?.call(callbackId, resultJson)
                    log("HTTP 回包已交脚本 callbackId=$callbackId url=$url")
                } catch (e: Exception) {
                    // QuickJS 透传的 JS 异常原文（含脚本回调 throw）：落盘 + console 尾部，不静默
                    log("宿主回调脚本失败: $e")
                    logConsoleTail()
                    // promise 拒绝降为 warn：脚本回调里的 Promise 尾部拒绝不影响本次导入/播放，
                    // 记 error 只会把「非致命」写成「致命」，且不能改 loadError（本路径也不改）。
                    if (isPromiseRejection(e)) {
                        emitLog("warn", "宿主回调脚本失败（promise 拒绝，非致命）: ${e.message}")
                    } else {
                        emitLog("error", "宿主回调脚本失败: ${e.message}")
                    }
                }
            }
        }
    }

    /**
     * Promise 桥：在 JS 侧把 request 处理器的 Promise settle 结果
     * 通过 __lx_resolve__ / __lx_reject__ 送回 Kotlin deferred。
     */
    private fun installPromiseBridge(ctx: QuickJSContext, deferred: CompletableDeferred<MusicUrlResult>) {
        val global = ctx.getGlobalObject()
        global.setProperty("__lx_resolve__", JSCallFunction { args ->
            val payload = args.getOrNull(0) as? String ?: "{}"
            jsHandler.post {
                deferred.complete(parseMusicUrlResult(payload))
            }
            null
        })
        global.setProperty("__lx_reject__", JSCallFunction { args ->
            val msg = args.getOrNull(0) as? String ?: "rejected"
            jsHandler.post {
                deferred.complete(MusicUrlResult(code = -1, message = msg))
            }
            null
        })
    }

    private fun parseMusicUrlResult(json: String): MusicUrlResult {
        // 裸串兜底：部分脚本（如杰翔）的 request 处理器直接 resolve 一个 URL 字符串，
        // 而不是 { url, quality, headers } 对象。首字符不是 { 就不必进 JSONObject。
        if (!json.trim().startsWith("{")) {
            bareUrlResultOrNull(json)?.let { return it }
        }
        return try {
            val o = JSONObject(json)
            MusicUrlResult(
                code = o.optInt("code", 200),
                url = o.optString("url", ""),
                lyric = o.optString("lyric", "").ifEmpty { null },
                quality = o.optString("quality", "").ifEmpty { null },
                type = o.optString("type", "").ifEmpty { null },
                size = o.optLong("size", 0).takeIf { it > 0 },
                message = o.optString("message", "").ifEmpty { null },
                headers = parseHeaders(o),
            )
        } catch (e: Exception) {
            // JSONObject 失败后再试一次裸串：脚本可能返回带前导空白/引号的形式。
            bareUrlResultOrNull(json)?.let { return it }
            MusicUrlResult(code = -1, message = "结果解析失败: ${e.message}")
        }
    }

    /**
     * 裸串兜底用：把脚本返回值还原成 http(s) 直链，不是裸串则返回 null。
     * preload 的 resolve 走 `__lx_resolve__(JSON.stringify(v))`，所以裸串到此
     * 是带引号的 JSON 字符串字面量（`"http://..."`），必须先去掉外层引号，
     * 否则 startsWith("http://") 永远不命中。
     */
    private fun extractBareUrl(raw: String): String? {
        var s = raw.trim()
        if (s.length >= 2 && s.first() == '"' && s.last() == '"') {
            s = s.substring(1, s.length - 1).trim()
        }
        // 只有看起来是 URL 的裸串才进入兜底；普通错误文本交给 JSONObject 报解析失败。
        val lower = s.lowercase()
        return if (lower.startsWith("http://") || lower.startsWith("https://") || s.contains("://")) s else null
    }

    /**
     * 裸串兜底的唯一出口：先还原成 URL 文本，再走 [PlayableUrl] 的同一道校验。
     * 非法地址返回 `code=-1` 的失败结果（不是成功），让 PlaybackResolver 继续换源/换档；
     * 日志打「判定原因 + 原文前 80 字符」，真机可直接定位是哪条脚本吐了脏地址。
     */
    private fun bareUrlResultOrNull(raw: String): MusicUrlResult? {
        val url = extractBareUrl(raw) ?: return null
        return when (val checked = PlayableUrl.check(url)) {
            is PlayableUrl.Check.Valid -> {
                val quality = currentRequestQuality
                Log.i(
                    "LxSource",
                    // 打完整地址：80 字符 preview 曾把文件名砍掉，真机看起来像「以 / 结尾的半截地址」。
                    "裸串兜底: quality=$quality len=${checked.url.length} url=${PlayableUrl.forLog(checked.url)}",
                )
                MusicUrlResult(code = 200, url = checked.url, quality = quality)
            }
            is PlayableUrl.Check.Invalid -> {
                Log.w(
                    "LxSource",
                    // 统一拒绝日志格式，真机可直接 grep：reject-url reason=… url=…
                    "reject-url reason=${checked.reason} source=bare url=${PlayableUrl.forLog(url)}",
                )
                MusicUrlResult(
                    code = -1,
                    message = "裸串兜底地址非法：${checked.reason}（原文：${PlayableUrl.preview(url)}）",
                )
            }
        }
    }

    /**
     * 脚本 resolve 的对象可能带 headers（Referer/User-Agent/Cookie 等），
     * 播放时必须原样带给 OkHttpDataSource，否则真机常见 403 / 无声。
     * 只丢键或值为空的项，值不改写。非对象或缺失时返回空表。
     */
    private fun parseHeaders(o: JSONObject): Map<String, String> {
        val h = o.optJSONObject("headers") ?: return emptyMap()
        if (h.length() == 0) return emptyMap()
        val out = LinkedHashMap<String, String>(h.length())
        for (key in h.keys()) {
            val v = h.optString(key, "")
            if (key.isNotBlank() && v.isNotBlank()) out[key.trim()] = v
        }
        return out
    }

    private fun emitLog(level: String, message: String) {
        _logs.tryEmit(SandboxLog(level, message))
        Log.d("LxSource", "[$level] $message")
        // 脚本 console 保留最近 40 行，落盘日志用
        synchronized(consoleTail) {
            consoleTail.addLast(level to message)
            while (consoleTail.size > 40) consoleTail.removeFirst()
        }
        // 实时落盘：脚本 console 每一行都进 import.log——超时/失败时不只靠尾部 40 行，
        // 脚本回调里 throw 的异常（preload 经 console.error 上报）也看得见。
        log("[$level] $message")
    }

    /**
     * 落盘日志：app 私有目录 logs/import.log，追加写，带时间戳。
     * 目的：导入失败不用赌 logcat 缓冲区——下次失败从文件里读原文。
     * 写失败静默（日志不能反过来弄坏导入）。
     */
    // jsHandler 线程与 ioExecutor 线程都会写，加锁防交错。
    private fun log(message: String) {
        val f = logFile ?: return
        try {
            synchronized(this) {
                f.appendText("[${java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())}] $message\n")
            }
        } catch (_: Exception) {}
    }

    /** 落盘日志目录：由 SourceManager 注入（app 私有目录 logs/）。空则不落盘。 */
    var logDir: String = ""
        set(value) {
            field = value
            logFile = null
        }

    /** 超时/失败时把脚本 console 最近若干行也写进落盘日志。 */
    private fun logConsoleTail() {
        synchronized(consoleTail) {
            if (consoleTail.isEmpty()) return
            log("---- 脚本 console 最近 ${consoleTail.size} 行 ----")
            consoleTail.forEach { (level, msg) -> log("  [$level] $msg") }
        }
    }

    /**
     * 判据取字符串而非异常类：QuickJS wrapper 的 UnhandledPromiseRejectionException 在
     * 不同版本里包在不同类中（有时只是 QuickJSException 带这段 message），按类名匹配会漏。
     */
    private fun isPromiseRejection(e: Throwable): Boolean {
        val text = "${e.javaClass.simpleName} ${e.message ?: ""}"
        return text.contains("UnhandledPromiseRejection", ignoreCase = true) ||
            text.contains("PromiseRejection", ignoreCase = true)
    }

    /**
     * SourceManager 在 latch 超时时同步调用：把原因原文 + console 尾部写进 import.log。
     * 为什么不能由引擎自己写：引擎内 postDelayed 兜底（INIT_WAIT_MS）与 SourceManager
     * 的 latch 几乎同时到期，latch 先到时 destroy() → quitSafely() 会把尚未到期的
     * postDelayed 消息丢弃（真机实证：引擎侧超时行从未落盘）。超时落盘必须由调用方同步触发。
     */
    fun reportFailure(reason: String) {
        log("==== 加载失败（宿主侧同步落盘）: $reason ====")
        logConsoleTail()
    }

    /**
     * scriptInfo 七字段，对齐 lx-music-mobile QuickJS.java L143 的 lx_setup 调用
     * (key, id, name, description, version, author, homepage, rawScript)。
     * id/version/author/homepage 导入时未知，留空；rawScript 是脚本源码本身，
     * 太大不塞进 JSON（lx 也只在 currentScriptInfo 里给脚本自己用），留空。
     */
    private fun scriptInfoJson(name: String): String =
        JSONObject()
            .put("id", "")
            .put("name", name)
            .put("description", "")
            .put("version", "")
            .put("author", "")
            .put("homepage", "")
            .put("rawScript", "")
            .toString()

    /** JSON 字符串字面量（含引号与转义），用于拼进 evaluate 的源码。 */
    private fun quote(s: String): String = "\"" + s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t") + "\""

    companion object {
        private const val REQUEST_TIMEOUT_MS = 30_000L
        /**
         * inited 等待上限 30s。出处（总管拍板 12-10）：lx 宿主无 inited 超时
         * （QuickJS.java 同步 evaluate + init 事件驱动），musicUrl 是 20s
         * （src/core/init/userApi/index.ts L52-57）；30s 是放宽版，覆盖野草源
         * 「先拉 npmjs 脚本体再发自己的请求」两级。只在脚本顶层执行完仍无
         * inited 也无 error 时触发。
         */
        private const val INIT_WAIT_MS = 30_000L

        /**
         * preload 脚本：构造 globalThis.lx（对齐 lx-music-mobile user-api-preload.js
         * 的精简版——保留 request/send/on/utils/env/currentScriptInfo 与长度检查，
         * 去掉冻结/Function 代理等加固层）。
         *
         * 有意偏离 lx 之处（不要照抄 lx 改回来）：
         * 1. **允许 eval / Function 构造器**。lx 的 preload 明确禁 eval
         *    （user-api-preload.js L545-547 globalThis.eval = throw、L548-563
         *    Function 构造器 Proxy 拦截），但野草源这类源运行时要从
         *    registry.npmjs.org 拉回脚本体再 eval，禁了它们就死。本期有意放开。
         * 2. 不冻结 lx 对象。TODO: 脚本可覆盖 lx.request 绕过宿主代理，本期不补
         *    （冻结 Function 构造器与放开 eval 冲突），元数据层稳定后再评估。
         */
        val PRELOAD_SCRIPT: String = """
'use strict'
globalThis.lx_setup = (key, scriptInfo) => {
  delete globalThis.lx_setup
  const _nativeCall = globalThis.__lx_native_call__
  const checkLength = (str, length = 1048576) => {
    if (typeof str == 'string' && str.length > length) throw new Error('Input too long')
    return str
  }
  const nativeCall = (action, data) => {
    data = JSON.stringify(data)
    checkLength(data, 2097152)
    _nativeCall(key, action, data)
  }

  // ---- utils（与 lx 移动端 preload 同签名；crypto 走宿主原生）----
  const utils = {
    crypto: {
      aesEncrypt(buffer, mode, key, iv) {
        return globalThis.__lx_native_call__utils_aes_encrypt(
          globalThis.__lx_native_call__utils_b642buf ? toB64(buffer) : toB64(buffer),
          mode, toB64(key), iv ? toB64(iv) : ''
        )
      },
      rsaEncrypt(buffer, key) {
        return globalThis.__lx_native_call__utils_rsa_encrypt(toB64(buffer), toB64(key))
      },
      randomBytes(size) {
        return globalThis.__lx_native_call__utils_random_bytes(size)
      },
      md5(str) {
        return globalThis.__lx_native_call__utils_str2md5(checkLength(String(str)))
      },
    },
    buffer: {
      from(input, encoding) {
        if (typeof input == 'string') {
          if (encoding == 'base64') return fromB64(input)
          if (encoding == 'hex') return fromHex(input)
          return utf8ToBytes(input)
        }
        if (Array.isArray(input) || ArrayBuffer.isView(input)) return new Uint8Array(input)
        throw new Error('buffer.from unsupported input')
      },
      bufToString(buf, format) {
        const bytes = buf instanceof Uint8Array ? buf : new Uint8Array(buf)
        if (format == 'hex') return toHex(bytes)
        if (format == 'base64') return toB64(bytes)
        return bytesToString(bytes)
      },
    },
  }
  function toB64(input) {
    let bytes
    if (typeof input == 'string') bytes = utf8ToBytes(input)
    else if (input instanceof Uint8Array) bytes = input
    else bytes = new Uint8Array(input)
    let s = ''
    for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i])
    return globalThis.__lx_native_call__utils_str2b64(s)
  }
  function fromB64(b64) {
    const s = globalThis.__lx_native_call__utils_b642buf(b64)
    return new Uint8Array(JSON.parse(s))
  }
  function fromHex(hex) {
    const out = []
    for (let i = 0; i < hex.length; i += 2) out.push(parseInt(hex.substr(i, 2), 16))
    return new Uint8Array(out)
  }
  function toHex(bytes) {
    let s = ''
    for (let i = 0; i < bytes.length; i++) s += ('0' + bytes[i].toString(16)).slice(-2)
    return s
  }
  function bytesToString(bytes) {
    let result = ''
    let i = 0
    while (i < bytes.length) {
      const byte = bytes[i]
      if (byte < 128) { result += String.fromCharCode(byte); i++ }
      else if (byte >= 192 && byte < 224) {
        result += String.fromCharCode(((byte & 31) << 6) | (bytes[i + 1] & 63)); i += 2
      } else {
        result += String.fromCharCode(((byte & 15) << 12) | ((bytes[i + 1] & 63) << 6) | (bytes[i + 2] & 63)); i += 3
      }
    }
    return result
  }
  function utf8ToBytes(str) {
    const out = []
    for (let i = 0; i < str.length; i++) {
      let c = str.charCodeAt(i)
      if (c < 128) out.push(c)
      else if (c < 2048) { out.push(192 | (c >> 6)); out.push(128 | (c & 63)) }
      else { out.push(224 | (c >> 12)); out.push(128 | ((c >> 6) & 63)); out.push(128 | (c & 63)) }
    }
    return new Uint8Array(out)
  }

  // ---- 事件 ----
  const callbacks = new Map()
  let callbackSeq = 0

  globalThis.lx = {
    EVENT_NAMES: { request: 'request', inited: 'inited', updateAlert: 'updateAlert' },
    version: '2.0.0',
    env: 'mobile',
    currentScriptInfo: scriptInfo,
    utils,
    request(url, options, callback) {
      const id = ++callbackSeq
      callbacks.set(id, callback)
      nativeCall('request', {
        callbackId: id,
        url: String(url),
        method: (options && options.method) || 'get',
        headers: (options && options.headers) || {},
        body: (options && options.body) || '',
        timeout: (options && options.timeout) || 30000,
      })
      return () => { callbacks.delete(id) }
    },
    send(eventName, data) {
      nativeCall(eventName, data || {})
      return Promise.resolve()
    },
    on(eventName, handler) {
      if (eventName == 'request') {
        // 桥接脚本的 async handler：settle 后走 __lx_resolve__/__lx_reject__
        globalThis.__lx_request_handler__ = handler
        // 通知宿主：处理器已注册，可以调用 __lx_native__ 了
        nativeCall('request_handler_ready', {})
        return Promise.resolve()
      }
      return Promise.reject(new Error('unsupported event: ' + eventName))
    },
  }

  // 宿主可调用的入口：执行脚本注册的 request 处理器
  globalThis.__lx_native__ = (params) => {
    const handler = globalThis.__lx_request_handler__
    if (!handler) return 'no request handler'
    try {
      const payload = JSON.parse(params)
      const ret = handler(payload)
      if (ret && typeof ret.then == 'function') {
        ret.then(v => globalThis.__lx_resolve__(JSON.stringify(v)),
                 e => globalThis.__lx_reject__(String(e && e.message || e)))
        return null
      }
      return JSON.stringify(ret)
    } catch (e) {
      return String(e && e.message || e)
    }
  }

  // 宿主回调 lx.request 的 callback（对齐 lx-music-mobile：宿主拿到响应后调脚本回调）。
  // body 语义核对过（总管第④条）：resp.body 必须是字符串——宿主侧 OkHttp 的
  // resp.body?.string() 经 JSON 序列化传到这里是 string，node harness 实证脚本
  // 按字符串 body 正常工作（inited 正常发出）。任何一层给成对象都会被脚本当 error。
  //
  // 回调契约（照抄 lx user-api-preload.js L464-477）：callback(err, resp, body) 三参。
  // 成功：err=null，resp={statusCode, statusMessage, headers, body}，body=响应体字符串；
  // 失败：err=Error，resp=null，body=null。
  // 之前只传 1 个参数（结果对象），脚本按 (err, resp) 读时 err 恒为 truthy 对象
  // → 永远走 reject 分支 → send('inited') 发不出 → 30s 超时。这是导入超时根因。
  globalThis.__lx_request_callback__ = (id, resultJson) => {
    const cb = callbacks.get(id)
    if (!cb) { console.error('回调丢失（已删除或 id 不匹配）: callbackId=' + id); return }
    callbacks.delete(id)
    let parsed
    try { parsed = JSON.parse(resultJson) } catch (e) { parsed = null }
    if (!parsed) { cb(new Error('宿主回包解析失败'), null, null); return }
    // 脚本回调若 throw：QuickJS 的 Error 带 stack，经 console.error 实时落盘
    // （emitLog 每行进 import.log）。宿主抓不到脚本异步链里的异常，这层是可见性的唯一保障。
    const deliver = (fn) => {
      try { fn() } catch (e) {
        console.error('脚本回调异常(callbackId=' + id + '): ' + ((e && e.stack) || e))
      }
    }
    if (parsed.ok) {
      const resp = {
        statusCode: parsed.status,
        statusMessage: '',
        headers: parsed.headers || {},
        body: parsed.body,
      }
      deliver(() => cb(null, resp, parsed.body))
    } else {
      deliver(() => cb(new Error(parsed.error || 'request failed'), null, null))
    }
  }
}
""".trimIndent()
    }
}
