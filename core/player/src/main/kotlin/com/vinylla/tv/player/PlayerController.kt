package com.vinylla.tv.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.vinylla.tv.player.cache.AudioCache
import com.vinylla.tv.player.model.ErrorKind
import java.io.File
import com.vinylla.tv.player.model.PlaybackState
import com.vinylla.tv.player.model.PlayerError
import com.vinylla.tv.player.model.PlayerState
import com.vinylla.tv.player.model.QueueSnapshot
import com.vinylla.tv.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 播放内核单例：ExoPlayer + OkHttpDataSource + 音频焦点 + 队列。
 * feature 层只消费 [state] 与 play/pause/seek/skip 方法，不接触 Media3 类型。
 * 注意：本类不做 MediaSessionService，服务层见 [VinyllaMediaSessionService]。
 */
@OptIn(UnstableApi::class)
class PlayerController private constructor(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /**
     * 队列快照（含 currentIndex）：Compose 队列 UI 的唯一数据源。
     * 任何改动队列的地方都必须经 [publishQueue] 同步这里，不许两处各自维护。
     */
    private val _queueState = MutableStateFlow(QueueSnapshot())
    val queueState: StateFlow<QueueSnapshot> = _queueState.asStateFlow()

    /**
     * 播放模式（列表循环/单曲循环/顺序/随机）。切换不打断当前播放、不重新取址；
     * 「播完自动下一首」的行为按模式走（见 onPlaybackStateChanged 的 STATE_ENDED 分支）。
     * 持久化：setMode 时写 PlaybackModePrefs，下次启动 [attachModePrefs] 恢复。
     */
    private val _mode = MutableStateFlow(PlaybackModePrefs.DEFAULT)
    val mode: StateFlow<PlaybackMode> = _mode.asStateFlow()

    private var modePrefs: PlaybackModePrefs? = null

    /** 接偏好存储：启动恢复上次模式。app 层在拿到 Context 后调一次。 */
    fun attachModePrefs(context: Context) {
        val prefs = PlaybackModePrefs(context)
        modePrefs = prefs
        _mode.value = prefs.get()
    }

    /** 切模式；当前曲继续播；同时持久化。 */
    fun setMode(mode: PlaybackMode) {
        _mode.value = mode
        modePrefs?.set(mode)
    }

    /** 当前队列视图：恒等于 [queueState] 的 items（feature 层用于上一首/下一首与通知栏）。 */
    val queue: List<Track> get() = _queueState.value.items

    /** 当前曲下标：-1 表示无当前曲。唯一数据源是 [queueState]，外部只读。 */
    val currentIndex: Int get() = _queueState.value.currentIndex

    private var retriedCurrent = false
    private var ducked = false
    private var pollerJob: Job? = null

    /**
     * ExoPlayer 线程收敛（一处解决，调用方不用各自打补丁）：
     * 所有会碰 `player.*` 的入口都经 [runOnPlayerThread]——已在主线程直接执行，
     * 否则 post 到主线程。重复调用（已在主线程时）不重复 post。
     * 广播协程（DefaultDispatcher）从任意线程调 play()/setQueue() 都安全。
     */
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private inline fun <T> runOnPlayerThread(crossinline block: () -> T): T {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return block()
        }
        // 非主线程：post 到主线程执行，同步等结果（播放操作是轻量状态调用，等待无风险）。
        val latch = java.util.concurrent.CountDownLatch(1)
        var result: T? = null
        mainHandler.post {
            try {
                result = block()
            } finally {
                latch.countDown()
            }
        }
        latch.await()
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** 音频文件缓存目录（filesDir/audio-cache），惰性初始化一次。 */
    private val audioCacheDir: File by lazy {
        File(context.applicationContext.filesDir, AudioCache.CACHE_DIR_NAME).apply { mkdirs() }
    }

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 60_000, 2_500, 5_000)
        .build()

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val focusHelper = PlayerAudioFocus(player, context) { loss -> onAudioFocusChange(loss) }

    // playerListener 声明在下方，init 块必须在它之后才能引用；
    // 把 addListener 移到 playerListener 声明之后。
    init {
        player.addListener(focusHelper)
    }

    // ---- 对外接口 ----

    fun setQueue(tracks: List<Track>, startIndex: Int = 0) = runOnPlayerThread {
        publishQueue(tracks, startIndex)
        if (startIndex >= 0 && startIndex < tracks.size) {
            retriedCurrent = false
            loadCurrent()
        }
    }

    fun play(track: Track) = setQueue(listOf(track), 0)

    fun playAt(index: Int) = runOnPlayerThread {
        if (index < 0 || index >= queue.size) return@runOnPlayerThread
        publishQueue(queue, index)
        retriedCurrent = false
        loadCurrent()
    }

    /**
     * 追加到队尾（契约 B2）：原队列为空 → 等价 [play] 第一首，返回 true；
     * 否则只追加、不动当前播放与 currentIndex，返回 false。
     */
    fun enqueue(tracks: List<Track>): Boolean {
        if (tracks.isEmpty()) return false
        if (queue.isEmpty()) {
            play(tracks.first())
            return true
        }
        publishQueue(queue + tracks, currentIndex)
        return false
    }

    /**
     * 插播下一首（契约 B2）：插到 currentIndex + 1，不动当前播放，返回 false；
     * currentIndex < 0（无当前曲）时等价 [play]，返回 true。
     */
    fun playNext(track: Track): Boolean {
        if (currentIndex < 0) {
            play(track)
            return true
        }
        val items = queue.toMutableList()
        items.add((currentIndex + 1).coerceAtMost(items.size), track)
        publishQueue(items, currentIndex)
        return false
    }

    /**
     * 删单曲（契约 B2）：越界返回 false。
     * - 删当前曲：走 [stop] 语义停住（不自动切曲）；删的是最后一首则 currentIndex = 新 size - 1，
     *   否则保持同值（即原来的下一首）；队列空则 currentIndex = -1 且 state 回 Idle。
     * - 删的不是当前曲且 index < currentIndex：currentIndex--，正在播的曲目不变。
     */
    fun removeAt(index: Int): Boolean = runOnPlayerThread {
        val items = queue.toMutableList()
        if (index < 0 || index >= items.size) return@runOnPlayerThread false
        items.removeAt(index)
        val wasCurrent = index == currentIndex
        if (items.isEmpty()) {
            publishQueue(items, -1)
            _state.update { it.copy(state = PlaybackState.Idle, track = null) }
            player.stop()
            return@runOnPlayerThread true
        }
        val newCurrentIndex = remapRemoveIndex(items, index, currentIndex)
        publishQueue(items, newCurrentIndex)
        if (wasCurrent) {
            // 停住当前播放，但保留队列与 currentIndex（stop 语义，不 loadCurrent）
            player.stop()
            _state.update {
                it.copy(
                    state = PlaybackState.Stopped,
                    isPlaying = false,
                    positionMs = 0,
                )
            }
        }
        true
    }

    /** 清空队列：currentIndex = -1、player.stop()、state = Idle（契约 B2）。 */
    fun clearQueue() = runOnPlayerThread {
        publishQueue(emptyList(), -1)
        player.stop()
        _state.update { it.copy(state = PlaybackState.Idle, track = null) }
    }

    /**
     * 纯重排（契约 B2）：越界或 from == to 返回 false。
     * 把下标 from 的元素移动到结果列表的下标 to（其余元素顺移让位）：
     * 例 [A,B,C] 播 B 时 moveItem(0,2) → [B,A,C]。
     * currentIndex 按曲目对象重算，不打断播放、不重新取址。
     */
    fun moveItem(from: Int, to: Int): Boolean {
        val items = queue.toMutableList()
        if (from < 0 || from >= items.size || to < 0 || to >= items.size || from == to) return false
        val currentTrack = items.getOrNull(currentIndex)
        // 先插后删：把元素放到结果列表的下标 to 处，其余元素顺移让位。
        // 若先删再插，[A,B,C] 播 B 时 moveItem(0,2) 会得到 [B,C,A]，与契约不符。
        val moved = items.removeAt(from)
        items.add((to + if (to > from) -1 else 0).coerceIn(0, items.size), moved)
        val newCurrentIndex = if (currentTrack == null) currentIndex else items.indexOf(currentTrack)
        publishQueue(items, newCurrentIndex)
        return true
    }

    /** 下一首（只看不跳）：= [queueState] 的 next（契约 B2）。 */
    fun peekNext(): Track? = queueState.value.next

    /** 停住（契约 B2）：player.stop()，保留队列与 currentIndex，state = Stopped。 */
    fun stop() = runOnPlayerThread {
        player.stop()
        _state.update {
            it.copy(
                state = PlaybackState.Stopped,
                isPlaying = false,
                positionMs = 0,
            )
        }
    }

    fun togglePlay() = runOnPlayerThread {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun playPause() = togglePlay()
    fun pause() = runOnPlayerThread { player.pause() }
    fun play() = runOnPlayerThread { player.play() }

    /** 供 app 层上报播放链路失败：message 原文直接进 state.error（不改写不翻译），下次成功起播由 loadCurrent() 清空。 */
    fun reportError(message: String) {
        _state.update {
            it.copy(
                state = PlaybackState.Stopped,
                isPlaying = false,
                error = PlayerError(ErrorKind.Unknown, message, 0),
            )
        }
    }

    fun seekTo(positionMs: Long) = runOnPlayerThread {
        player.seekTo(positionMs.coerceAtLeast(0))
    }

    fun skipNext() = playAt(currentIndex + 1)

    /** 错误重试：清 error、复位重试标记，重新走一次 loadCurrent（空 url 会重新按需取址）。 */
    fun retryCurrent() = runOnPlayerThread {
        _state.update { it.copy(error = null, state = PlaybackState.Loading) }
        retriedCurrent = false
        loadCurrent()
    }

    /**
     * 上一首：基准是 ExoPlayer 的 currentPosition（track 起点起算，seek 后跟随 seek 位置）。
     * currentPosition > 3 秒 → 回本曲开头；否则 → 上一首。
     * 对齐 lx-music-mobile src/core/player/player.ts 的 findIndex-1 向前索引语义，
     * 3 秒规则是本 App 的补充，基准时刻写死为 currentPosition，不引入别的语义。
     */
    fun skipPrevious() = runOnPlayerThread {
        if (player.currentPosition > 3_000) seekTo(0) else playAt(currentIndex - 1)
    }

    /** 供 MediaSessionService 转发按键/通知操作。 */
    fun hasQueue() = queue.isNotEmpty()

    fun currentTrack(): Track? = queue.getOrNull(currentIndex)

    /** 仅供本模块的 MediaSessionService 使用；feature 层不要调用。返回 ExoPlayer 具体类型，保证 MediaSession 真绑定。 */
    internal fun playerForSession(): ExoPlayer = player

    fun release() {
        pollerJob?.cancel()
        focusHelper.release()
        player.removeListener(playerListener)
        player.removeListener(focusHelper)
        player.release()
        scope.coroutineContext[Job]?.cancel()
    }

    // ---- 内部 ----

    /**
     * 队列与 currentIndex 的唯一写入口：两者永远一起更新，杜绝两处各自维护。
     * [index] 越界时收敛到 [-1, size-1]；空队列一律 -1。
     */
    private fun publishQueue(items: List<Track>, index: Int) {
        val clamped = if (items.isEmpty()) -1 else index.coerceIn(-1, items.size - 1)
        _queueState.value = QueueSnapshot(items, clamped)
    }

    /**
     * 诊断日志（TAG=PlayerWire，冻结期只加日志不改行为）：
     * 定位「校验过的 url 与进 Media3 的串不一致」——打完整码点、trim 对比、Uri 归一化对比、header key 列表。
     */
    private fun logLoadDiagnostics(track: com.vinylla.tv.player.model.Track) {
        runCatching {
            val url = track.url
            val uriNormalized = android.net.Uri.parse(url).toString()
            val uriChanged = uriNormalized != url
            val codepoints = url.take(120).map { it.code }.joinToString(",") { it.toString() }
            android.util.Log.i(
                WIRE_TAG,
                "loadCurrent url.len=${url.length} trimSame=${url == url.trim()} " +
                    "uriChanged=$uriChanged uri.len=${uriNormalized.length} " +
                    "uri.head40=${uriNormalized.take(40)} uri.tail40=${uriNormalized.takeLast(40)} " +
                    "headerKeys=${track.headers.keys.joinToString(",")}",
            )
            android.util.Log.d(WIRE_TAG, "loadCurrent url.cp120=[$codepoints]")
        }
    }

    /**
     * URL 解析器入口（按需取址）：当前曲 url 为空时 loadCurrent 先调它换出带地址的 Track。
     * app 层注入（PlaybackResolver + QualityPrefs），解析结果进 UrlCache（重复播放不再打音源）。
     */
    private var urlResolver: (suspend (Track) -> Track?)? = null

    fun setUrlResolver(resolver: suspend (Track) -> Track?) {
        urlResolver = resolver
    }

    private fun loadCurrent() {
        val track = queue.getOrNull(currentIndex) ?: return
        logLoadDiagnostics(track)
        if (track.url.isBlank()) {
            // 空地址不 prepare（空串进 ExoPlayer 必报 Malformed URL）：
            // IO 线程按需取址，成功替换队列那条（保持 currentIndex/顺序），失败进错误态。
            scope.launch(Dispatchers.Main.immediate) { _state.update { it.copy(state = PlaybackState.Loading) } }
            scope.launch {
                val resolver = urlResolver
                val resolved = resolver?.invoke(track)
                runOnPlayerThread {
                    if (resolved == null) {
                        _state.update {
                            it.copy(
                                state = PlaybackState.Stopped,
                                isPlaying = false,
                                error = PlayerError(ErrorKind.Unknown, "取址失败：${track.name} - ${track.singer}", 0),
                            )
                        }
                        retriedCurrent = true // 已按需取址失败，别再自动重试空地址
                        return@runOnPlayerThread
                    }
                    // 替换队列里那一条（保序保 currentIndex）
                    val items = queue.toMutableList()
                    if (currentIndex in items.indices) {
                        items[currentIndex] = resolved
                        publishQueue(items, currentIndex)
                    }
                    retriedCurrent = false
                    loadCurrent() // 现在有 url 了，正常装载
                }
            }
            return
        }
        // 全局共享一个 OkHttpClient（对齐 lx-music-mobile src/utils/request.js：一处
        // defaultHeaders、单个 httpFetch 实例，所有音源共用）。逐曲 UA/Referer 不新建
        // client，而是为本曲单独建一个轻量 OkHttpDataSource.Factory（无独立连接池/线程池），
        // header 经 setDefaultRequestProperties 注入（Media3 1.4.1 官方 API）。
        val upstream = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(track.headers["User-Agent"] ?: DEFAULT_UA)
            .setDefaultRequestProperties(track.headers)
        // 音频文件缓存：只对 http(s) 媒体生效（其它协议保持直连），缓存 key 用完整 URL。
        // 边播边存的流式缓存，播过的片段重播直接命中本地，不再打网络；
        // UrlCache（取址结果）与此分工：首次取址用，两者互补。
        val isHttp = track.url.startsWith("http://") || track.url.startsWith("https://")
        val dsFactory: DataSource.Factory = if (isHttp) {
            AudioCache.dataSourceFactory(upstream, audioCacheDir)
        } else {
            upstream
        }
        val msFactory = DefaultMediaSourceFactory(dsFactory)
        player.setMediaSource(msFactory.createMediaSource(track.toMediaItem()))
        player.prepare()
        _state.update {
            it.copy(
                state = PlaybackState.Loading,
                track = track,
                positionMs = 0,
                bufferedMs = 0,
                durationMs = 0, // lx 的 interval 是格式化字符串，时长以播放器解析结果为准
                isPrepared = false,
                isPlaying = false,
                error = null,
            )
        }
        focusHelper.requestFocus()
        player.playWhenReady = true
        startPoller()
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setUri(url)
        .setMediaId(lxId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist(singer)
                .setAlbumTitle(albumName)
                .setIsPlayable(true)
                .build(),
        )
        .build()

    private val playerListener = object : Player.Listener {
        init { player.addListener(this) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(state = PlaybackState.Buffering) }
                Player.STATE_READY -> _state.update {
                    it.copy(
                        state = if (player.isPlaying) PlaybackState.Playing else PlaybackState.Paused,
                        isPrepared = true,
                        durationMs = player.duration.coerceAtLeast(0),
                    )
                }
                Player.STATE_ENDED -> {
                    // 「播完自动下一首」按模式走（手动 skipNext 不受 SINGLE_LOOP 限制，见 skipNext）。
                    when (val decision = nextOnEnd(_mode.value, queue.size, currentIndex)) {
                        NextOnEnd.ReplayCurrent -> {
                            // 同一首从头再播：不走取址、命中现有媒体。
                            player.seekTo(0)
                            player.play()
                        }
                        is NextOnEnd.PlayAt -> playAt(decision.index)
                        NextOnEnd.Stop -> stop()
                    }
                }
                Player.STATE_IDLE -> _state.update { it.copy(state = PlaybackState.Idle) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    state = when {
                        it.state == PlaybackState.Loading -> PlaybackState.Loading
                        isPlaying -> PlaybackState.Playing
                        it.isPrepared -> PlaybackState.Paused
                        else -> it.state
                    },
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val kind = classify(error)
            val detail = describeError(error)
            // 诊断：Media3 实际拿去请求的 uri（对比 loadCurrent 里打的原始串）。
            runCatching {
                val dsUri = generateSequence(error.cause) { it.cause }
                    .filterIsInstance<androidx.media3.datasource.HttpDataSource.HttpDataSourceException>()
                    .firstOrNull()?.dataSpec?.uri?.toString().orEmpty()
                android.util.Log.w(
                    WIRE_TAG,
                    "onPlayerError ds.uri.len=${dsUri.length} head40=${dsUri.take(40)} tail40=${dsUri.takeLast(40)}",
                )
            }
            // 首次错误原文必须落日志：下面自动重试一次，失败态不会写进 state，只有日志能查。
            Log.w(TAG, "播放失败 kind=$kind 第${if (retriedCurrent) 2 else 1}次 $detail", error)
            // 网络 / 5xx 自动重试一次
            if (!retriedCurrent && (kind == ErrorKind.Network || kind == ErrorKind.Http5xx)) {
                retriedCurrent = true
                _state.update {
                    it.copy(
                        state = PlaybackState.Loading,
                        isPlaying = false,
                        isPrepared = false,
                        error = PlayerError(kind, "首次播放失败，正在自动重试一次：$detail", 0),
                    )
                }
                scope.launch {
                    delay(800)
                    loadCurrent()
                }
                return
            }
            _state.update {
                it.copy(
                    state = PlaybackState.Error,
                    isPlaying = false,
                    error = PlayerError(kind, detail, if (retriedCurrent) 1 else 0),
                )
            }
        }
    }

    /**
     * 把 [PlaybackException] 拼成一行可读文本，给播放页原样显示：
     * `errorCode=ERROR_CODE_IO_BAD_HTTP_STATUS：… ← InvalidResponseCodeException: 403`。
     * 原文为空时不留空串，根因链最多取 3 层。
     */
    private fun describeError(error: PlaybackException): String {
        val sb = StringBuilder("errorCode=").append(error.errorCodeName)
        error.message?.takeIf { it.isNotBlank() }?.let { sb.append("：").append(it.trim()) }
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 3) {
            sb.append(" ← ").append(cause.javaClass.simpleName)
            cause.message?.takeIf { it.isNotBlank() }?.let { sb.append(": ").append(it.trim()) }
            cause = cause.cause
            depth++
        }
        return sb.toString()
    }

    private fun classify(error: PlaybackException): ErrorKind = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        -> ErrorKind.Network

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            if (error.message?.contains(Regex("\\b4\\d{2}\\b")) == true) ErrorKind.Http4xx else ErrorKind.Http5xx

        PlaybackException.ERROR_CODE_DECODING_FAILED -> ErrorKind.Decode

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> ErrorKind.Network

        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> ErrorKind.Unknown
        else -> if (error.cause != null) ErrorKind.Network else ErrorKind.Unknown
    }

    private fun onAudioFocusChange(loss: FocusLoss) {
        when (loss) {
            FocusLoss.DUCK -> {
                if (player.isPlaying) { ducked = true; player.volume = 0.2f }
            }
            FocusLoss.PAUSE -> {
                if (player.isPlaying) player.pause()
            }
            FocusLoss.GAIN -> {
                if (ducked) { player.volume = 1f; ducked = false }
            }
        }
    }

    private fun startPoller() {
        pollerJob?.cancel()
        pollerJob = scope.launch {
            while (true) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0),
                        bufferedMs = player.bufferedPosition.coerceAtLeast(0),
                        durationMs = player.duration.coerceAtLeast(0),
                    )
                }
                delay(500)
            }
        }
    }

    companion object {
        private const val TAG = "PlayerController"
        private const val WIRE_TAG = "PlayerWire"
        private const val DEFAULT_UA = "VinyllaTV/0.1 (Android TV)"

        /**
         * 纯索引变换（可单测，无 Android 依赖）：[items] 是删掉下标 [index] 之后的列表，
         * 求原当前曲（原下标 [currentIndex]）删除后的新下标。
         * - 删的不是当前曲且在当前曲之前 → currentIndex - 1（曲目跟随）；
         * - 删的是当前曲 → 契约 B2：保持同值，越界收敛到新列表末尾；
         * - 空列表 → -1。
         */
        internal fun remapRemoveIndex(items: List<Track>, index: Int, currentIndex: Int): Int {
            if (items.isEmpty()) return -1
            val wasCurrent = index == currentIndex
            return when {
                wasCurrent -> currentIndex.coerceAtMost(items.size - 1)
                index < currentIndex -> currentIndex - 1
                else -> currentIndex
            }
        }

        @Volatile
        private var instance: PlayerController? = null

        /** 全局唯一 OkHttpClient：对齐 lx-music-mobile src/utils/request.js 的单实例形态。 */
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun get(context: Context): PlayerController = instance ?: synchronized(this) {
            instance ?: PlayerController(context.applicationContext, sharedClient).also { instance = it }
        }
    }
}

enum class FocusLoss { DUCK, PAUSE, GAIN }
