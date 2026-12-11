package com.vinylla.tv.source.import

import android.content.Context
import android.util.Log
import com.vinylla.tv.source.SourceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * 局域网音源导入服务：电视端起一个极小的 HTTP 服务，手机浏览器打开页面即可上传
 * 音源脚本，走 [SourceManager.importFile] 同一个导入主流程。
 *
 * 只用于同一局域网内一次性导入，不做加固：除 token + 4 位配对码之外不设别的防护，
 * 导入成功后由调用方（界面）调 [stop] 彻底停下服务。
 *
 * 页面无外链资源（电视/手机可能都不通外网），样式全部内联。
 */
class LocalImportServer(context: Context, manager: SourceManager) {

    private val appContext = context.applicationContext
    private val manager = manager

    private val _state = MutableStateFlow<ImportServerState>(ImportServerState.Idle)
    val state: StateFlow<ImportServerState> = _state.asStateFlow()

    private val lock = Any()
    private val random = SecureRandom()

    @Volatile private var running = false
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var token: String? = null
    @Volatile private var pairCode: String? = null
    @Volatile private var pool: ExecutorService? = null

    /**
     * 起服务（幂等）：已运行直接返回当前信息。失败返回 null，原因写进 [state]。
     * 成功后 url 里已带 token，手机上打开即可用，不需要手动抄 token。
     */
    fun start(): ImportServerInfo? = synchronized(lock) {
        if (running) return@synchronized (_state.value as? ImportServerState.Running)?.info
        val socket = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", 0))
            }
        } catch (e: Exception) {
            val msg = "启动失败：" + (e.message ?: e.javaClass.simpleName)
            Log.w(TAG, "start 失败: $msg")
            _state.value = ImportServerState.Failed(msg)
            return@synchronized null
        }
        val ip = findLanIpv4()
        if (ip == null) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            val msg = "启动失败：未找到局域网 IPv4 地址（电视是否已连 Wi-Fi/网线？）"
            Log.w(TAG, "start 失败: $msg")
            _state.value = ImportServerState.Failed(msg)
            return@synchronized null
        }
        val newToken = randomHex(16)
        val newCode = String.format(Locale.US, "%04d", random.nextInt(10000))
        val url = "http://$ip:${socket.localPort}/?t=$newToken"
        val executor = Executors.newFixedThreadPool(2)
        token = newToken
        pairCode = newCode
        serverSocket = socket
        pool = executor
        running = true
        acceptThread = thread(name = "vinylla-import-accept", isDaemon = true) {
            acceptLoop(socket, executor)
        }
        val info = ImportServerInfo(url, newCode)
        _state.value = ImportServerState.Running(info)
        Log.i(TAG, "start 成功 port=${socket.localPort} code=$newCode url=$url")
        info
    }

    /** 停服务：关监听、停线程池、清引用。可重复调用。 */
    fun stop() {
        synchronized(lock) {
            if (!running) {
                _state.value = ImportServerState.Stopped
                return
            }
            running = false
            try {
                serverSocket?.close()
            } catch (e: Exception) {
                Log.w(TAG, "stop 关闭监听失败: " + (e.message ?: e.javaClass.simpleName))
            }
            pool?.shutdownNow()
            serverSocket = null
            acceptThread = null
            pool = null
            token = null
            pairCode = null
            _state.value = ImportServerState.Stopped
            Log.i(TAG, "stop")
        }
    }

    private fun acceptLoop(socket: ServerSocket, executor: ExecutorService) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (e: Exception) {
                if (running) {
                    Log.w(TAG, "accept 中断: " + (e.message ?: e.javaClass.simpleName))
                }
                return
            }
            try {
                executor.execute { handleClient(client) }
            } catch (e: Exception) {
                Log.w(TAG, "提交客户端任务失败: " + (e.message ?: e.javaClass.simpleName))
                try {
                    client.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    /** 找本机局域网 IPv4：优先站点本地地址（192.168/10/172.16），否则兜底第一个候选。 */
    private fun findLanIpv4(): String? {
        val interfaces = try {
            NetworkInterface.getNetworkInterfaces()
        } catch (e: Exception) {
            Log.w(TAG, "枚举网卡失败: " + (e.message ?: e.javaClass.simpleName))
            return null
        } ?: return null
        var fallback: String? = null
        while (interfaces.hasMoreElements()) {
            val intf = interfaces.nextElement()
            try {
                if (!intf.isUp || intf.isLoopback) continue
                val addresses = intf.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address !is Inet4Address) continue
                    if (address.isLoopbackAddress) continue
                    val host = address.hostAddress ?: continue
                    if (address.isSiteLocalAddress) return host
                    if (fallback == null) fallback = host
                }
            } catch (_: Exception) {
            }
        }
        return fallback
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = IO_TIMEOUT_MS
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            val head = readHead(input) ?: return
            val parts = head.line.split(' ')
            val method = parts.getOrNull(0) ?: ""
            val target = parts.getOrNull(1) ?: "/"
            val path = target.substringBefore('?')
            val query = parseQuery(target.substringAfter('?', ""))
            when {
                (method == "GET" && (path == "/" || path == "/index.html")) -> {
                    if (query["t"] != token) {
                        respond(output, 403, resultPage("无法访问", "链接无效，请在电视上的导入页重新打开新链接。"))
                    } else {
                        respond(output, 200, formPage())
                    }
                }

                method == "POST" && path == "/upload" -> handleUpload(head, input, output, query)
                else -> respond(output, 404, resultPage("没有这个页面", "请回到导入页重新打开链接。"))
            }
        } catch (e: Exception) {
            Log.w(TAG, "处理请求失败: " + (e.message ?: e.javaClass.simpleName))
        } finally {
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun handleUpload(
        head: RequestHead,
        input: InputStream,
        output: OutputStream,
        query: Map<String, String>,
    ) {
        val length = head.headers["content-length"]?.toIntOrNull()
        if (length == null || length <= 0 || length > MAX_BODY_BYTES) {
            respond(output, 200, resultPage("上传失败", "请求体为空或超过 2MB 上限，请换一个更小的脚本文件。"))
            return
        }
        val boundary = boundaryOf(head.headers["content-type"]) ?: run {
            respond(output, 200, resultPage("上传失败", "请求不是 multipart/form-data。"))
            return
        }
        val body = readFully(input, length) ?: run {
            respond(output, 200, resultPage("上传失败", "请求体读取中断，请重试。"))
            return
        }
        val parts = parseMultipart(body, boundary)
        val formToken = parts.firstOrNull { it.name == "token" }?.text()?.ifEmpty { null } ?: query["t"]
        val formCode = parts.firstOrNull { it.name == "code" }?.text()?.ifEmpty { null } ?: query["code"]
        if (formToken != token || formCode == null || formCode != pairCode) {
            respond(output, 403, resultPage("无法访问", "4 位码或链接无效，请在电视上确认后重试。"))
            return
        }
        val filePart = parts.firstOrNull { it.name == "file" }
        if (filePart == null || filePart.content.isEmpty()) {
            respond(output, 200, resultPage("上传失败", "没有收到脚本文件，请选择 .js 文件后再上传。"))
            return
        }
        if (filePart.content.size > MAX_SCRIPT_BYTES) {
            val kb = filePart.content.size / 1024
            respond(output, 200, resultPage("上传失败", "脚本过大（${kb}KB），上限 2048KB，请换一个更小的脚本文件。"))
            return
        }
        val fileName = (filePart.fileName ?: "source.js").trim().substringAfterLast('/').substringAfterLast('\\')
        val displayName = fileName.substringBeforeLast('.').trim().takeIf { it.isNotEmpty() }
        var temp: File? = null
        try {
            val tmpDir = File(appContext.filesDir, "import-tmp")
            temp = File(tmpDir, UUID.randomUUID().toString() + ".js")
            temp.parentFile?.mkdirs()
            temp.writeBytes(filePart.content)
            val result = runBlocking { manager.importFile(temp, displayName) }
            val info = result.getOrNull()
            if (info != null) {
                respond(output, 200, successPage(info.id, info.name))
            } else {
                val reason = manager.lastImportError.value
                    ?: result.exceptionOrNull()?.message
                    ?: "未知错误"
                respond(output, 200, resultPage("导入失败", reason))
            }
        } catch (e: Exception) {
            val reason = e.message ?: e.javaClass.simpleName
            Log.w(TAG, "写临时文件或导入失败: $reason")
            respond(output, 200, resultPage("导入失败", reason))
        } finally {
            temp?.delete()
        }
    }

    private fun boundaryOf(contentType: String?): String? {
        if (contentType == null) return null
        val lower = contentType.lowercase(Locale.US)
        val index = lower.indexOf("boundary=")
        if (!lower.startsWith("multipart/form-data") || index < 0) return null
        // 取值的下标用 lowercase 算，值本身切原始字符串，避免边界的大小写被改坏
        var value = contentType.substring(index + "boundary=".length).trim()
        if (value.startsWith("\"")) value = value.removeSurrounding("\"")
        return value.substringBefore(';').trim().ifEmpty { null }
    }

    private fun parseMultipart(body: ByteArray, boundary: String): List<Part> {
        val delimiter = "--$boundary"
        val crlfDelimiter = "\r\n--$boundary"
        val result = ArrayList<Part>()
        var pos = indexOf(body, delimiter, 0)
        if (pos < 0) return result
        var cursor = pos + delimiter.length
        while (cursor <= body.size) {
            if (startsWith(body, cursor, "--")) break
            if (startsWith(body, cursor, "\r\n")) cursor += 2
            val headEnd = indexOf(body, CRLF2, cursor)
            if (headEnd < 0) break
            val contentStart = headEnd + CRLF2.size
            val next = indexOf(body, crlfDelimiter, contentStart)
            if (next < 0) break
            val headText = body.copyOfRange(cursor, headEnd).decodeToString()
            result.add(buildPart(headText, body.copyOfRange(contentStart, next)))
            pos = indexOf(body, delimiter, next + 2)
            if (pos < 0) break
            cursor = pos + delimiter.length
        }
        return result
    }

    private fun buildPart(headText: String, content: ByteArray): Part {
        var name: String? = null
        var fileName: String? = null
        for (line in headText.split("\r\n")) {
            val lower = line.lowercase(Locale.US)
            if (!lower.startsWith("content-disposition")) continue
            for (match in PARAM_REGEX.findAll(line)) {
                val key = match.groupValues[1].lowercase(Locale.US)
                val value = match.groupValues[2]
                when (key) {
                    "name" -> name = value
                    "filename" -> fileName = value
                }
            }
        }
        return Part(name, fileName, content)
    }

    private fun readHead(input: InputStream): RequestHead? {
        val buffer = ByteArray(MAX_HEAD_BYTES)
        var size = 0
        while (size < buffer.size) {
            val b = input.read()
            if (b < 0) return null
            buffer[size] = b.toByte()
            size++
            if (size >= 4 &&
                buffer[size - 4] == 0x0D.toByte() && buffer[size - 3] == 0x0A.toByte() &&
                buffer[size - 2] == 0x0D.toByte() && buffer[size - 1] == 0x0A.toByte()
            ) {
                return parseHead(String(buffer, 0, size, Charsets.ISO_8859_1))
            }
        }
        return null
    }

    private fun parseHead(raw: String): RequestHead {
        val lines = raw.split("\r\n")
        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            headers[line.substring(0, colon).trim().lowercase(Locale.US)] = line.substring(colon + 1).trim()
        }
        return RequestHead(lines.firstOrNull() ?: "", headers)
    }

    private fun readFully(input: InputStream, length: Int): ByteArray? {
        val data = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(data, read, length - read)
            if (n < 0) return null
            read += n
        }
        return data
    }

    private fun respond(output: OutputStream, code: Int, body: String) {
        val reason = when (code) {
            200 -> "OK"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        try {
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            output.write(bytes)
            output.flush()
        } catch (e: Exception) {
            Log.w(TAG, "写响应失败: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    private fun formPage(): String = page(
        "导入音源脚本",
        """
        <h1>导入音源脚本</h1>
        <p class="hint">在手机上选择音源脚本（.js）上传到电视，导入后即可启用。脚本不会上传到任何服务器，只存电视本地。</p>
        <form method="post" action="/upload" enctype="multipart/form-data">
          <input type="hidden" name="token" value="$token">
          <label for="code">电视上显示的 4 位码</label>
          <input id="code" name="code" type="text" inputmode="numeric" pattern="[0-9]{4}" maxlength="4"
                 required autocomplete="off" placeholder="0000">
          <label for="file">音源脚本文件</label>
          <input id="file" name="file" type="file" accept=".js,application/javascript,text/javascript" required>
          <button type="submit">上传并导入</button>
        </form>
        """.trimIndent(),
    )

    private fun successPage(id: String, name: String): String = page(
        "导入成功",
        """
        <h1>导入成功</h1>
        <p class="ok">音源「${escape(name)}」已导入并加载完成。</p>
        <p class="hint">id: ${escape(id)}</p>
        <p class="hint">回到电视，在「设置 → 音源管理」里可以启用或自检这条音源。</p>
        <p class="hint">现在可以在电视上点「关闭导入服务」了。</p>
        """.trimIndent(),
    )

    private fun resultPage(title: String, message: String): String = page(
        title,
        """
        <h1>${escape(title)}</h1>
        <p class="fail">${escape(message)}</p>
        <p class="hint">返回到导入页重新上传，或在电视上重新打开导入服务。</p>
        """.trimIndent(),
    )

    private fun page(title: String, body: String): String = """
        <!DOCTYPE html>
        <html lang="zh-CN">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>${escape(title)}</title>
        <style>
        body{font-family:-apple-system,"PingFang SC","Microsoft YaHei",sans-serif;background:#0f1115;color:#e8e8ec;margin:0;padding:24px;line-height:1.6}
        h1{font-size:20px;margin:0 0 12px}
        .hint{color:#9aa0aa;font-size:13px;margin:8px 0}
        .ok{color:#5ad1a0;font-size:15px}
        .fail{color:#ff8080;font-size:15px;word-break:break-all}
        form{background:#181b21;border:1px solid #262a33;border-radius:12px;padding:16px;margin:16px 0}
        label{display:block;font-size:13px;color:#9aa0aa;margin:12px 0 6px}
        input[type=text],input[type=file]{width:100%;box-sizing:border-box;background:#0f1115;color:#e8e8ec;border:1px solid #2e333d;border-radius:8px;padding:10px;font-size:16px}
        button{width:100%;margin-top:18px;background:#3b82f6;color:#fff;border:0;border-radius:8px;padding:12px;font-size:16px}
        </style>
        </head>
        <body>
        $body
        </body>
        </html>
    """.trimIndent()

    /** HTML 转义：只处理会破坏结构的四个字符，错误原文其余部分原样显示。 */
    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        val builder = StringBuilder(byteCount * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            builder.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return builder.toString()
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val index = pair.indexOf('=')
            val key = if (index < 0) pair else pair.substring(0, index)
            val value = if (index < 0) "" else pair.substring(index + 1)
            try {
                result[URLDecoder.decode(key, "UTF-8")] = URLDecoder.decode(value, "UTF-8")
            } catch (_: Exception) {
            }
        }
        return result
    }

    private fun indexOf(haystack: ByteArray, pattern: ByteArray, from: Int): Int {
        if (pattern.isEmpty()) return from.coerceIn(0, haystack.size)
        var i = from
        while (i + pattern.size <= haystack.size) {
            var match = true
            for (j in pattern.indices) {
                if (haystack[i + j] != pattern[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
            i++
        }
        return -1
    }

    private fun indexOf(haystack: ByteArray, needle: String, from: Int): Int =
        indexOf(haystack, needle.toByteArray(Charsets.UTF_8), from)

    private fun startsWith(data: ByteArray, offset: Int, text: String): Boolean {
        val pattern = text.toByteArray(Charsets.UTF_8)
        if (offset < 0 || offset + pattern.size > data.size) return false
        for (j in pattern.indices) {
            if (data[offset + j] != pattern[j]) return false
        }
        return true
    }

    private class RequestHead(val line: String, val headers: Map<String, String>)

    private class Part(val name: String?, val fileName: String?, val content: ByteArray) {
        fun text(): String = content.decodeToString()
    }

    private companion object {
        private const val TAG = "LocalImportServer"
        private const val MAX_SCRIPT_BYTES = 2 * 1024 * 1024
        private const val MAX_BODY_BYTES = MAX_SCRIPT_BYTES + 64 * 1024
        private const val MAX_HEAD_BYTES = 8 * 1024
        private const val IO_TIMEOUT_MS = 30_000
        private val HEX = "0123456789abcdef".toCharArray()
        private val CRLF2 = "\r\n\r\n".toByteArray(Charsets.UTF_8)
        private val PARAM_REGEX = Regex("([\\w-]+)=\"([^\"]*)\"")
    }
}

/** 起服务成功后交给界面显示的信息：手机打开的地址 + 电视上显示的 4 位配对码。 */
data class ImportServerInfo(val url: String, val code: String)

/** 导入服务状态，界面据此显示地址页/已停止/失败原因。 */
sealed interface ImportServerState {
    data object Idle : ImportServerState
    data class Running(val info: ImportServerInfo) : ImportServerState
    data object Stopped : ImportServerState
    data class Failed(val message: String) : ImportServerState
}
